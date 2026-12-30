export PATH := $(HOME)/.local/bin:$(PATH)

.DEFAULT_GOAL := help

.PHONY: help env-init apk apk-debug apk-clean apk-check distribute distribute-build distribute-only distribute-check test lint check clean

SHELL_QUOTE = '$(subst ','\'',$(1))'

help: ## Show available Memories targets
	@echo "Memories — Available Make Targets"
	@echo ""
	@awk 'BEGIN {FS = ":.*## "} /^[a-zA-Z0-9_-]+:.*## / {printf "  make %-18s %s\n", $$1, $$2}' $(MAKEFILE_LIST)
	@echo ""
	@echo "Tip: Run 'make env-init' to create a gitignored .env from .env.example,"
	@echo "     'make apk-check' to verify your local Android SDK / JDK & .env setup,"
	@echo "     or 'make distribute-check' to verify Firebase App Distribution readiness."

env-init: ## Create gitignored .env from .env.example (if missing)
	@if [ ! -f .env ]; then cp .env.example .env && echo "Created gitignored .env from .env.example"; else echo ".env already exists"; fi

apk: ## Build standalone sideloadable release APK (./memories.apk)
	@bash scripts/build-apk.sh

apk-debug: ## Build debug APK (./memories.apk)
	@bash scripts/build-apk.sh --debug

apk-clean: ## Clean Gradle build caches and build standalone release APK
	@bash scripts/build-apk.sh --clean

apk-check: ## Check JDK 17-21, Android SDK 35, Gradle, and .env readiness
	@bash scripts/build-apk.sh --check

distribute: ## Bump version, build release APK, and upload via Firebase App Distribution
	@MEMORIES_DIST_GROUPS=$(call SHELL_QUOTE,$(GROUPS)) \
	 MEMORIES_DIST_TESTERS=$(call SHELL_QUOTE,$(TESTERS)) \
	 MEMORIES_DIST_NOTES=$(call SHELL_QUOTE,$(NOTES)) \
	 MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) \
	 bash scripts/distribute-apk.sh --build

distribute-build: distribute ## Alias for 'make distribute' (build + upload)

distribute-only: ## Upload existing ./memories.apk without rebuilding
	@MEMORIES_DIST_GROUPS=$(call SHELL_QUOTE,$(GROUPS)) \
	 MEMORIES_DIST_TESTERS=$(call SHELL_QUOTE,$(TESTERS)) \
	 MEMORIES_DIST_NOTES=$(call SHELL_QUOTE,$(NOTES)) \
	 MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) \
	 bash scripts/distribute-apk.sh

distribute-check: ## Check Firebase App Distribution readiness (App ID, CLI, Auth, APK)
	@MEMORIES_DIST_APK=$(call SHELL_QUOTE,$(APK)) bash scripts/distribute-apk.sh --check

test: ## Run all JVM + Robolectric unit tests
	@bash scripts/build-apk.sh --gradle :app:testDebugUnitTest

lint: ## Run Android Lint on debug variant
	@bash scripts/build-apk.sh --gradle :app:lintDebug

check: ## Run unit tests and Android Lint
	@bash scripts/build-apk.sh --gradle :app:testDebugUnitTest :app:lintDebug

clean: ## Remove Gradle build outputs and ./memories.apk
	@rm -f memories.apk
	@bash scripts/build-apk.sh --gradle clean
