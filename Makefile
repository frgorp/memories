export PATH := $(HOME)/.local/bin:$(PATH)

.DEFAULT_GOAL := help

MCJ_REPO ?= https://github.com/frgorp/mcj.git
MCJ_DIR  ?= $(CURDIR)/.mcj

# Resolve mcj binary: explicit MCJ > sibling ../mcj/build/mcj > ~/.local/bin/mcj > local checkout .mcj/build/mcj
ifndef MCJ
  ifneq ($(wildcard $(CURDIR)/../mcj/build/mcj),)
    MCJ_BIN := $(CURDIR)/../mcj/build/mcj
  else ifneq ($(wildcard $(HOME)/.local/bin/mcj),)
    MCJ_BIN := $(HOME)/.local/bin/mcj
  else
    MCJ_BIN := $(MCJ_DIR)/build/mcj
  endif
else
  MCJ_BIN := $(MCJ)
endif

.PHONY: help env-init mcj compile dex apk apk-debug apk-release apk-clean apk-check daemon-start daemon-stop daemon-status distribute distribute-build distribute-only distribute-check test lint check clean

SHELL_QUOTE = '$(subst ','\'',$(1))'

help: ## Show available Memories targets (mcj-powered fast incremental builds)
	@echo "Memories — Available Make Targets (mcj toolchain)"
	@echo ""
	@awk 'BEGIN {FS = ":.*## "} /^[a-zA-Z0-9_-]+:.*## / {printf "  make %-18s %s\n", $$1, $$2}' $(MAKEFILE_LIST)
	@echo ""
	@echo "mcj binary: $(MCJ_BIN)"
	@echo "Tip: Run 'make daemon-start' once for ~1s incremental compiles and ~2.8s APK repacks."

env-init: ## Create gitignored .env from .env.example (if missing)
	@if [ ! -f .env ]; then cp .env.example .env && echo "Created gitignored .env from .env.example"; else echo ".env already exists"; fi

mcj: ## Ensure mcj compiler is available (clones & builds from GitHub if missing)
	@if [ ! -x "$(MCJ_BIN)" ]; then \
		if [ "$(MCJ_BIN)" != "$(MCJ_DIR)/build/mcj" ]; then \
			echo "Error: MCJ binary not found or not executable: $(MCJ_BIN)" >&2; \
			exit 1; \
		fi; \
		if [ ! -d "$(MCJ_DIR)/.git" ]; then \
			echo "==> Cloning mcj from $(MCJ_REPO) into $(MCJ_DIR)..."; \
			git clone --depth 1 "$(MCJ_REPO)" "$(MCJ_DIR)"; \
		fi; \
		echo "==> Building mcj..."; \
		$(MAKE) -C "$(MCJ_DIR)" build; \
	fi

compile: mcj ## Fast incremental compile check (.class only, no DEX/APK)
	@"$(MCJ_BIN)" build "$(CURDIR)" --no-dex

dex: mcj ## Fast incremental compile + native Android classes.dex
	@"$(MCJ_BIN)" build "$(CURDIR)"

apk: mcj ## Build standalone signed sideloadable APK (./memories.apk) via mcj
	@"$(MCJ_BIN)" build "$(CURDIR)" --apk "$(CURDIR)/memories.apk"

apk-debug: apk ## Alias for 'make apk' (fast mcj debug APK -> ./memories.apk)

apk-release: ## Build R8-minified release APK (./memories.apk) via Gradle (bumps version & reloads .env)
	@bash scripts/build-apk.sh

apk-clean: mcj ## Clean mcj caches and rebuild ./memories.apk from scratch
	@"$(MCJ_BIN)" build "$(CURDIR)" --clean --apk "$(CURDIR)/memories.apk"

apk-check: mcj ## Check mcj, Android SDK, classpath, and .env readiness
	@"$(MCJ_BIN)" build "$(CURDIR)" --check
	@if [ -f .env ]; then echo "Env (.env):   present"; else echo "Env (.env):   missing (run 'make env-init')"; fi

daemon-start: mcj ## Start persistent hot mcjd daemon for ~1s incremental builds
	@"$(MCJ_BIN)" daemon start

daemon-stop: mcj ## Stop persistent mcjd daemon
	@"$(MCJ_BIN)" daemon stop

daemon-status: mcj ## Show mcjd daemon status
	@"$(MCJ_BIN)" daemon status

distribute: apk ## Build ./memories.apk via mcj and upload via Firebase App Distribution
	@MEMORIES_DIST_GROUPS=$(call SHELL_QUOTE,$(GROUPS)) \
	 MEMORIES_DIST_TESTERS=$(call SHELL_QUOTE,$(TESTERS)) \
	 MEMORIES_DIST_NOTES=$(call SHELL_QUOTE,$(NOTES)) \
	 MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) \
	 bash scripts/distribute-apk.sh

distribute-build: distribute ## Alias for 'make distribute' (build + upload)

distribute-only: ## Upload existing ./memories.apk without rebuilding
	@MEMORIES_DIST_GROUPS=$(call SHELL_QUOTE,$(GROUPS)) \
	 MEMORIES_DIST_TESTERS=$(call SHELL_QUOTE,$(TESTERS)) \
	 MEMORIES_DIST_NOTES=$(call SHELL_QUOTE,$(NOTES)) \
	 MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) \
	 bash scripts/distribute-apk.sh

distribute-check: ## Check Firebase App Distribution readiness (App ID, CLI, Auth, APK)
	@MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) bash scripts/distribute-apk.sh --check

test: ## Run all JVM + Robolectric unit tests via Gradle
	@bash scripts/build-apk.sh --gradle :app:testDebugUnitTest

lint: ## Run Android Lint on debug variant via Gradle
	@bash scripts/build-apk.sh --gradle :app:lintDebug

check: mcj ## Fast incremental compile + DEX verification via mcj
	@"$(MCJ_BIN)" build "$(CURDIR)"

clean: ## Remove mcj build outputs and ./memories.apk
	@rm -rf "$(CURDIR)/memories.apk" "$(CURDIR)/memories.apk.idsig" "$(CURDIR)/app/build/mcj"
