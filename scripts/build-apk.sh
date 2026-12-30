#!/usr/bin/env bash
set -euo pipefail

# Memories Android APK builder
# Builds a standalone, sideloadable Android APK via Gradle with automatic
# JDK 17-21 + Android SDK 35 detection, redacted .env status checks, and
# monotonic versionCode / versionName stamping (without dirtying git).

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$ROOT_DIR"

# Prepend ~/.local/bin if present
if [[ -d "$HOME/.local/bin" ]]; then
  case ":$PATH:" in
    *":$HOME/.local/bin:"*) ;;
    *) export PATH="$HOME/.local/bin:$PATH" ;;
  esac
fi

BUILD_VARIANT="release"
CLEAN_BUILD=false
CHECK_ONLY=false
GRADLE_PASSTHROUGH=false
GRADLE_TASKS=()
OUTPUT_APK="$ROOT_DIR/memories.apk"

usage() {
  cat <<'EOF'
Usage: scripts/build-apk.sh [options]

Options:
  (default)          Build standalone sideloadable release APK (./memories.apk)
  --debug            Build debug APK (./memories.apk)
  --clean            Run Gradle 'clean' before assembling the APK
  --check            Verify JDK 17-21, Android SDK 35, Gradle, and .env readiness
  --gradle <tasks>   Run arbitrary Gradle task(s) with detected JAVA_HOME / ANDROID_HOME
  -o, --output       Override output APK path (default: ./memories.apk)
  -h, --help         Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --debug)
      BUILD_VARIANT="debug"
      shift
      ;;
    --clean)
      CLEAN_BUILD=true
      shift
      ;;
    --check)
      CHECK_ONLY=true
      shift
      ;;
    --gradle)
      GRADLE_PASSTHROUGH=true
      shift
      if [[ $# -eq 0 ]]; then
        echo "Error: --gradle requires at least one Gradle task." >&2
        exit 2
      fi
      GRADLE_TASKS=("$@")
      break
      ;;
    -o|--output)
      if [[ $# -lt 2 ]]; then
        echo "Error: $1 requires a file path argument." >&2
        exit 2
      fi
      OUTPUT_APK="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Error: Unknown option '$1'" >&2
      echo "" >&2
      usage >&2
      exit 2
      ;;
  esac
done

# ---------------------------------------------------------------------------
# Gitignored .env inspector (never echoes raw secret values)
# Precedence matches app/build.gradle.kts:
#   1. Shell env MEMORIES_*
#   2. .env MEMORIES_*
#   3. Shell env EXPO_PUBLIC_* (Penpal fallback)
#   4. .env EXPO_PUBLIC_* (Penpal fallback)
# ---------------------------------------------------------------------------

trim_whitespace() {
  local s="$1"
  s="${s#"${s%%[![:space:]]*}"}"
  s="${s%"${s##*[![:space:]]}"}"
  printf '%s' "$s"
}

declare -A DOTENV_MAP=()

load_dotenv_file() {
  local file_path="$ROOT_DIR/.env"
  [[ -f "$file_path" ]] || return 0

  local dq_re='^"([^"]*)"[[:space:]]*(#.*)?$'
  local sq_re="^'([^']*)'[[:space:]]*(#.*)?$"
  local comment_re='^([^#]*[^[:space:]])[[:space:]]+#.*$'

  local line raw_key key val
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    line="$(trim_whitespace "$line")"
    [[ -z "$line" || "$line" == \#* ]] && continue

    if [[ "$line" == export[[:space:]]* ]]; then
      line="${line#export}"
      line="$(trim_whitespace "$line")"
    fi

    [[ "$line" == *=* ]] || continue
    raw_key="${line%%=*}"
    val="${line#*=}"

    key="$(trim_whitespace "$raw_key")"
    case "$key" in
      MEMORIES_GEMINI_API_KEY|MEMORIES_FIREBASE_API_KEY|MEMORIES_FIREBASE_ANDROID_API_KEY|MEMORIES_FIREBASE_PROJECT_ID|MEMORIES_FIREBASE_APP_ID|MEMORIES_FIREBASE_ANDROID_APP_ID|MEMORIES_FIREBASE_STORAGE_BUCKET|MEMORIES_FIREBASE_MESSAGING_SENDER_ID|MEMORIES_GOOGLE_WEB_CLIENT_ID|MEMORIES_RELEASE_STORE_FILE|MEMORIES_RELEASE_STORE_PASSWORD|MEMORIES_RELEASE_KEY_ALIAS|MEMORIES_RELEASE_KEY_PASSWORD|EXPO_PUBLIC_GEMINI_API_KEY|EXPO_PUBLIC_FIREBASE_API_KEY|EXPO_PUBLIC_FIREBASE_ANDROID_API_KEY|EXPO_PUBLIC_FIREBASE_PROJECT_ID|EXPO_PUBLIC_FIREBASE_APP_ID|EXPO_PUBLIC_FIREBASE_ANDROID_APP_ID|EXPO_PUBLIC_FIREBASE_STORAGE_BUCKET|EXPO_PUBLIC_FIREBASE_MESSAGING_SENDER_ID|EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID)
        ;;
      *)
        continue
        ;;
    esac

    val="$(trim_whitespace "$val")"
    if [[ "$val" =~ $dq_re ]]; then
      val="${BASH_REMATCH[1]}"
    elif [[ "$val" =~ $sq_re ]]; then
      val="${BASH_REMATCH[1]}"
    elif [[ "$val" == \"*\" && ${#val} -ge 2 ]]; then
      val="${val:1:${#val}-2}"
    elif [[ "$val" == \'*\' && ${#val} -ge 2 ]]; then
      val="${val:1:${#val}-2}"
    else
      if [[ "$val" == \#* ]]; then
        val=""
      elif [[ "$val" =~ $comment_re ]]; then
        val="${BASH_REMATCH[1]}"
      fi
      val="$(trim_whitespace "$val")"
    fi

    [[ -z "$val" ]] && continue
    DOTENV_MAP["$key"]="$val"
  done < "$file_path"
}

RESOLVED_CFG_VAL=""
RESOLVED_CFG_SRC=""

resolve_cfg() {
  # Usage: resolve_cfg "PRIMARY_KEY1 PRIMARY_KEY2" "FALLBACK_KEY1 FALLBACK_KEY2"
  local primary_keys="$1"
  local fallback_keys="${2:-}"
  local k
  RESOLVED_CFG_VAL=""
  RESOLVED_CFG_SRC=""

  for k in $primary_keys; do
    if [[ -n "${!k:-}" ]]; then
      RESOLVED_CFG_VAL="${!k}"
      RESOLVED_CFG_SRC="shell env ($k)"
      return 0
    fi
  done
  for k in $primary_keys; do
    if [[ -n "${DOTENV_MAP[$k]:-}" ]]; then
      RESOLVED_CFG_VAL="${DOTENV_MAP[$k]}"
      RESOLVED_CFG_SRC=".env ($k)"
      return 0
    fi
  done
  for k in $fallback_keys; do
    if [[ -n "${!k:-}" ]]; then
      RESOLVED_CFG_VAL="${!k}"
      RESOLVED_CFG_SRC="shell env ($k)"
      return 0
    fi
  done
  for k in $fallback_keys; do
    if [[ -n "${DOTENV_MAP[$k]:-}" ]]; then
      RESOLVED_CFG_VAL="${DOTENV_MAP[$k]}"
      RESOLVED_CFG_SRC=".env ($k)"
      return 0
    fi
  done
  return 1
}

print_env_config_status() {
  local mode="${1:-check}"
  local prefix=""
  if [[ "$mode" == "build" ]]; then
    prefix="    "
  fi

  if resolve_cfg "MEMORIES_GEMINI_API_KEY" "EXPO_PUBLIC_GEMINI_API_KEY"; then
    echo "${prefix}[OK]      Gemini key:    configured (source: $RESOLVED_CFG_SRC)"
  else
    echo "${prefix}[INFO]    Gemini key:    not set in .env (can still be entered in Settings; run 'make env-init')"
  fi

  local fb_project_src="" fb_api_key="" fb_app_id=""
  if resolve_cfg "MEMORIES_FIREBASE_PROJECT_ID" "EXPO_PUBLIC_FIREBASE_PROJECT_ID"; then
    fb_project_src="$RESOLVED_CFG_SRC"
    if resolve_cfg "MEMORIES_FIREBASE_ANDROID_API_KEY MEMORIES_FIREBASE_API_KEY" "EXPO_PUBLIC_FIREBASE_ANDROID_API_KEY EXPO_PUBLIC_FIREBASE_API_KEY"; then
      fb_api_key="set"
    fi
    if resolve_cfg "MEMORIES_FIREBASE_ANDROID_APP_ID MEMORIES_FIREBASE_APP_ID" "EXPO_PUBLIC_FIREBASE_ANDROID_APP_ID EXPO_PUBLIC_FIREBASE_APP_ID"; then
      fb_app_id="set"
    fi
    if [[ -n "$fb_api_key" && -n "$fb_app_id" ]]; then
      echo "${prefix}[OK]      Firebase sync: configured (project ID set, source: $fb_project_src)"
    else
      echo "${prefix}[WARN]    Firebase sync: project ID set (source: $fb_project_src), but FIREBASE[_ANDROID]_API_KEY or FIREBASE[_ANDROID]_APP_ID is missing"
    fi
  else
    echo "${prefix}[INFO]    Firebase sync: not set in .env (optional — app runs 100% locally)"
  fi

  if resolve_cfg "MEMORIES_GOOGLE_WEB_CLIENT_ID" "EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID"; then
    echo "${prefix}[OK]      Google OAuth:  Web Client ID configured (source: $RESOLVED_CFG_SRC)"
  else
    echo "${prefix}[INFO]    Google OAuth:  Web Client ID not set (optional — needed for Google Sign-In)"
  fi

  if resolve_cfg "MEMORIES_RELEASE_STORE_FILE" ""; then
    echo "${prefix}[OK]      Signing:       custom release keystore configured ($RESOLVED_CFG_SRC)"
  else
    echo "${prefix}[INFO]    Signing:       default Android debug keystore (sideloadable; matches local SHA-1)"
  fi
}

# ---------------------------------------------------------------------------
# Environment detection helpers (JDK 17-21 for Gradle 8.7 & Android SDK 35)
# ---------------------------------------------------------------------------

parse_java_major() {
  local java_bin="$1"
  local ver_str major
  ver_str="$("$java_bin" -version 2>&1 | awk -F'"' '/version "/ {print $2; exit}' || true)"
  if [[ -z "$ver_str" ]]; then
    echo "0"
    return
  fi
  if [[ "$ver_str" == 1.* ]]; then
    major="$(echo "$ver_str" | cut -d. -f2)"
  else
    major="$(echo "$ver_str" | cut -d. -f1)"
  fi
  echo "${major:-0}"
}

parse_java_version_string() {
  local java_bin="$1"
  "$java_bin" -version 2>&1 | awk -F'"' '/version "/ {print $2; exit}' || true
}

resolve_java_home_from_bin() {
  local java_bin="$1"
  local real_bin
  if command -v readlink >/dev/null 2>&1; then
    real_bin="$(readlink -f "$java_bin" 2>/dev/null || echo "$java_bin")"
  else
    real_bin="$java_bin"
  fi
  dirname "$(dirname "$real_bin")"
}

is_valid_jdk_home() {
  local dir="$1"
  [[ -x "$dir/bin/java" && -x "$dir/bin/javac" && -x "$dir/bin/jlink" ]]
}

detect_java() {
  local candidate major
  JAVA_DETECTED_HOME=""
  JAVA_DETECTED_VERSION=""
  JAVA_DETECTED_MAJOR=0

  # 1. Respect existing JAVA_HOME if it is a complete JDK compatible with Gradle 8.7 (JDK 17-21)
  if [[ -n "${JAVA_HOME:-}" ]] && is_valid_jdk_home "$JAVA_HOME"; then
    major="$(parse_java_major "$JAVA_HOME/bin/java")"
    if (( major >= 17 && major <= 21 )); then
      JAVA_DETECTED_HOME="$JAVA_HOME"
      JAVA_DETECTED_VERSION="$(parse_java_version_string "$JAVA_HOME/bin/java")"
      JAVA_DETECTED_MAJOR="$major"
      return 0
    fi
  fi

  # 2. Gather candidate JDK homes (prefer JDK 17, then JDK 18-21)
  local candidates=()
  local path_java_home=""

  # Project/toolchain cached JDKs and Gradle-provisioned JDKs
  candidates+=(
    "$HOME/.cache/mulingo-toolchain/jdk-17"
    "/usr/local/google/home/$USER/.cache/mulingo-toolchain/jdk-17"
  )
  for dir in "$HOME/.gradle/jdks"/*; do
    [[ -d "$dir" ]] && candidates+=("$dir")
  done

  if [[ -x "/usr/libexec/java_home" ]]; then
    for req in 17 21; do
      candidate="$(/usr/libexec/java_home -v "$req" 2>/dev/null || true)"
      [[ -n "$candidate" ]] && candidates+=("$candidate")
    done
  fi

  # Android Studio bundled JBR
  candidates+=(
    "/opt/android-studio/jbr"
    "/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  )

  # Standard Linux JVM locations
  for pattern in \
    /usr/lib/jvm/java-17-* \
    /usr/lib/jvm/temurin-17-* \
    /usr/lib/jvm/java-21-* \
    /usr/lib/jvm/temurin-21-* \
    /usr/lib/jvm/default-java \
    /usr/lib/jvm/java-* \
    /usr/local/buildtools/java/jdk; do
    if [[ -d "$pattern" ]]; then
      candidates+=("$pattern")
    fi
  done

  if command -v javac >/dev/null 2>&1; then
    path_java_home="$(resolve_java_home_from_bin "$(command -v javac)")"
    candidates+=("$path_java_home")
  fi
  if command -v java >/dev/null 2>&1; then
    path_java_home="$(resolve_java_home_from_bin "$(command -v java)")"
    candidates+=("$path_java_home")
  fi

  # Pick best candidate compatible with Gradle 8.7:
  #   tier 1: JDK 17 (exact project target)
  #   tier 2: JDK 18-21 (supported by Gradle 8.7)
  local chosen_home="" chosen_ver="" chosen_major=0 chosen_tier=99
  local fallback_home="" fallback_ver="" fallback_major=0
  local tier
  for candidate in ${candidates[@]+"${candidates[@]}"}; do
    is_valid_jdk_home "$candidate" || continue
    major="$(parse_java_major "$candidate/bin/java")"
    if (( major >= 17 && major <= 21 )); then
      if (( major == 17 )); then
        tier=1
      else
        tier=2
      fi
      if (( tier < chosen_tier )); then
        chosen_home="$candidate"
        chosen_ver="$(parse_java_version_string "$candidate/bin/java")"
        chosen_major="$major"
        chosen_tier="$tier"
        if (( chosen_tier == 1 )); then
          break
        fi
      fi
    elif (( major > fallback_major )); then
      fallback_home="$candidate"
      fallback_ver="$(parse_java_version_string "$candidate/bin/java")"
      fallback_major="$major"
    fi
  done

  if [[ -n "$chosen_home" ]]; then
    export JAVA_HOME="$chosen_home"
    JAVA_DETECTED_HOME="$chosen_home"
    JAVA_DETECTED_VERSION="$chosen_ver"
    JAVA_DETECTED_MAJOR="$chosen_major"
    return 0
  fi

  if [[ -n "$fallback_home" ]]; then
    JAVA_DETECTED_HOME="$fallback_home"
    JAVA_DETECTED_VERSION="$fallback_ver"
    JAVA_DETECTED_MAJOR="$fallback_major"
  fi
  return 1
}

read_local_properties_sdk() {
  local props="$ROOT_DIR/local.properties"
  [[ -f "$props" ]] || return 0
  local raw
  raw="$(awk -F= '/^[[:space:]]*sdk\.dir[[:space:]]*=/ {sub(/^[^=]*=/, ""); print; exit}' "$props" 2>/dev/null || true)"
  raw="${raw%$'\r'}"
  raw="$(trim_whitespace "$raw")"
  raw="${raw//\\:/:}"
  raw="${raw//\\\\/\\}"
  printf '%s' "$raw"
}

detect_android_sdk() {
  ANDROID_DETECTED_SDK=""
  local candidates=()
  [[ -n "${ANDROID_HOME:-}" ]] && candidates+=("$ANDROID_HOME")
  [[ -n "${ANDROID_SDK_ROOT:-}" ]] && candidates+=("$ANDROID_SDK_ROOT")
  local props_sdk
  props_sdk="$(read_local_properties_sdk)"
  [[ -n "$props_sdk" ]] && candidates+=("$props_sdk")
  candidates+=(
    "$HOME/Android/Sdk"
    "$HOME/.cache/classicmaclauncher-sdk"
    "/usr/local/google/home/$USER/.cache/classicmaclauncher-sdk"
    "$HOME/Library/Android/sdk"
    "/usr/lib/android-sdk"
    "/opt/android-sdk"
    "/opt/android/sdk"
  )

  local dir
  for dir in ${candidates[@]+"${candidates[@]}"}; do
    if [[ -d "$dir" ]]; then
      ANDROID_DETECTED_SDK="$dir"
      export ANDROID_HOME="$dir"
      export ANDROID_SDK_ROOT="$dir"
      if [[ -d "$dir/platform-tools" ]]; then
        export PATH="$dir/platform-tools:$PATH"
      fi
      if [[ -d "$dir/cmdline-tools/latest/bin" ]]; then
        export PATH="$dir/cmdline-tools/latest/bin:$PATH"
      fi
      return 0
    fi
  done

  return 1
}

human_size() {
  local file="$1"
  if command -v du >/dev/null 2>&1; then
    du -h "$file" | awk '{print $1}'
  else
    ls -lh "$file" | awk '{print $5}'
  fi
}

# ---------------------------------------------------------------------------
# Gradle passthrough mode (--gradle <tasks...>)
# ---------------------------------------------------------------------------

if [[ "$GRADLE_PASSTHROUGH" == true ]]; then
  if ! detect_java; then
    echo "Error: Complete JDK 17-21 (with javac & jlink) is required for Gradle 8.7." >&2
    if [[ -n "$JAVA_DETECTED_VERSION" ]]; then
      echo "Found JDK $JAVA_DETECTED_VERSION at $JAVA_DETECTED_HOME (incompatible with Gradle 8.7)." >&2
    fi
    exit 1
  fi
  if ! detect_android_sdk; then
    echo "Error: Android SDK not found. Set ANDROID_HOME or create local.properties." >&2
    exit 1
  fi
  chmod +x "$ROOT_DIR/gradlew"
  exec "$ROOT_DIR/gradlew" "${GRADLE_TASKS[@]}"
fi

# ---------------------------------------------------------------------------
# Preflight check mode (--check)
# ---------------------------------------------------------------------------

load_dotenv_file

if [[ "$CHECK_ONLY" == true ]]; then
  echo "Memories Android APK Preflight Check"
  echo "===================================="

  local_ready=true

  if [[ -x "$ROOT_DIR/gradlew" || -f "$ROOT_DIR/gradlew" ]]; then
    echo "[OK]      Gradle:        ./gradlew present (Gradle 8.7 wrapper)"
  else
    echo "[MISSING] Gradle:        ./gradlew not found"
    local_ready=false
  fi

  if [[ -f "$ROOT_DIR/.env" ]]; then
    echo "[OK]      .env file:     present (gitignored)"
  else
    echo "[INFO]    .env file:     not created yet (run 'make env-init' to create from .env.example)"
  fi

  print_env_config_status "check"

  if detect_java; then
    echo "[OK]      JDK:           $JAVA_DETECTED_VERSION ($JAVA_DETECTED_HOME)"
  else
    if [[ -n "$JAVA_DETECTED_VERSION" ]]; then
      echo "[MISSING] JDK:           found JDK $JAVA_DETECTED_VERSION ($JAVA_DETECTED_HOME), but Gradle 8.7 requires JDK 17-21 with jlink"
    else
      echo "[MISSING] JDK:           JDK 17-21 (with javac & jlink) not found"
    fi
    local_ready=false
  fi

  if detect_android_sdk; then
    echo "[OK]      Android SDK:   $ANDROID_DETECTED_SDK"
    if [[ -d "$ANDROID_DETECTED_SDK/platforms/android-35" ]]; then
      echo "[OK]      Platform 35:   installed ($ANDROID_DETECTED_SDK/platforms/android-35)"
    else
      echo "[WARN]    Platform 35:   android-35 not found yet (Gradle may download or require sdkmanager)"
    fi
  else
    echo "[MISSING] Android SDK:   not found (ANDROID_HOME unset and no standard SDK path exists)"
    local_ready=false
  fi

  if command -v adb >/dev/null 2>&1; then
    echo "[OK]      adb:           $(command -v adb)"
  else
    echo "[INFO]    adb:           not found (optional — needed only for 'adb install -r memories.apk')"
  fi

  echo ""
  if [[ "$local_ready" == true ]]; then
    echo "Result: READY for local APK builds! Run 'make apk' to build ./memories.apk."
    exit 0
  else
    echo "Result: NOT READY for local Gradle APK builds on this machine."
    exit 1
  fi
fi

# ---------------------------------------------------------------------------
# Local standalone APK build (Gradle)
# ---------------------------------------------------------------------------

if ! detect_java; then
  echo "Error: Complete JDK 17-21 (with javac & jlink) is required for Gradle 8.7." >&2
  if [[ -n "$JAVA_DETECTED_VERSION" ]]; then
    echo "Found JDK $JAVA_DETECTED_VERSION at $JAVA_DETECTED_HOME." >&2
  fi
  echo "Install OpenJDK 17 (or 21) JDK and point JAVA_HOME to it." >&2
  exit 1
fi

if ! detect_android_sdk; then
  echo "Error: Android SDK not found. Set ANDROID_HOME or copy local.properties.example to local.properties." >&2
  exit 1
fi

# Compute strictly monotonic Android versionCode & versionName without dirtying git
# Precedence: explicit VERSION_CODE / VERSION_NAME env vars > max(git commit count, prev + 1)
VERSION_CODE_FILE="$ROOT_DIR/.memories-version-code"

compute_next_version() {
  local git_count prev_code base_major_minor explicit_code explicit_name

  git_count="$(git -C "$ROOT_DIR" rev-list --count HEAD 2>/dev/null || echo 1)"
  [[ "$git_count" =~ ^[0-9]+$ ]] || git_count=1

  prev_code=0
  if [[ -f "$VERSION_CODE_FILE" ]]; then
    prev_code="$(tr -dc '0-9' < "$VERSION_CODE_FILE" 2>/dev/null || echo 0)"
    [[ -n "$prev_code" ]] || prev_code=0
  fi

  explicit_code="${VERSION_CODE:-${MEMORIES_VERSION_CODE:-}}"
  if [[ -n "$explicit_code" ]]; then
    if [[ ! "$explicit_code" =~ ^[0-9]+$ ]] || (( explicit_code < 1 )); then
      echo "Error: VERSION_CODE must be a positive integer (got '$explicit_code')." >&2
      exit 2
    fi
    RESOLVED_VERSION_CODE="$explicit_code"
  else
    RESOLVED_VERSION_CODE=$(( prev_code + 1 ))
    if (( git_count > RESOLVED_VERSION_CODE )); then
      RESOLVED_VERSION_CODE=$git_count
    fi
  fi

  explicit_name="${VERSION_NAME:-${MEMORIES_VERSION_NAME:-}}"
  if [[ -n "$explicit_name" ]]; then
    RESOLVED_VERSION_NAME="$explicit_name"
  else
    base_major_minor="1.0"
    RESOLVED_VERSION_NAME="${base_major_minor}.${RESOLVED_VERSION_CODE}"
  fi
}

compute_next_version

echo "==> Building Memories Android APK ($BUILD_VARIANT)"
echo "    Package:       com.frgorp.memories"
echo "    Version:       $RESOLVED_VERSION_NAME (versionCode $RESOLVED_VERSION_CODE)"
echo "    JAVA_HOME:     $JAVA_HOME (Java $JAVA_DETECTED_VERSION)"
echo "    ANDROID_HOME:  $ANDROID_HOME"
print_env_config_status "build"

chmod +x "$ROOT_DIR/gradlew"

GRADLE_ARGS=()
if [[ "$CLEAN_BUILD" == true ]]; then
  GRADLE_ARGS+=(clean)
fi

if [[ "$BUILD_VARIANT" == "debug" ]]; then
  GRADLE_TASK=":app:assembleDebug"
  BUILT_APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
else
  GRADLE_TASK=":app:assembleRelease"
  BUILT_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
fi
GRADLE_ARGS+=(
  "$GRADLE_TASK"
  "-PMEMORIES_VERSION_CODE=$RESOLVED_VERSION_CODE"
  "-PMEMORIES_VERSION_NAME=$RESOLVED_VERSION_NAME"
)

echo ""
echo "==> Running Gradle (${GRADLE_ARGS[*]})..."
"$ROOT_DIR/gradlew" "${GRADLE_ARGS[@]}"

if [[ ! -f "$BUILT_APK" ]]; then
  echo "Error: Expected APK not found at $BUILT_APK" >&2
  exit 1
fi

mkdir -p "$(dirname "$OUTPUT_APK")"
cp -f "$BUILT_APK" "$OUTPUT_APK"
printf '%s\n' "$RESOLVED_VERSION_CODE" > "$VERSION_CODE_FILE"
APK_SIZE="$(human_size "$OUTPUT_APK")"

echo ""
echo "=================================================================="
echo "Memories APK built successfully!"
echo "  Variant: $BUILD_VARIANT"
echo "  Version: $RESOLVED_VERSION_NAME (versionCode $RESOLVED_VERSION_CODE)"
echo "  Output:  $OUTPUT_APK ($APK_SIZE)"
echo ""
echo "Install on a connected Android device (USB debugging enabled):"
echo "  adb install -r $(basename "$OUTPUT_APK")"
echo ""
echo "Or upload privately via Firebase App Distribution:"
echo "  make distribute-only"
echo "=================================================================="
