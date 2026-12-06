.PHONY: fmt fast check check-changed operator-key

# Testcontainers does not follow the Docker CLI context (OrbStack, Colima, Rancher).
# When DOCKER_HOST is not set, give it the endpoint of the active context.
ifndef DOCKER_HOST
DOCKER_CONTEXT_HOST := $(shell docker context inspect --format '{{.Endpoints.docker.Host}}' 2>/dev/null)
ifneq ($(DOCKER_CONTEXT_HOST),)
export DOCKER_HOST := $(DOCKER_CONTEXT_HOST)
endif
endif

# Extra Gradle arguments, for example to run without the caches (docs/agents/harness.md):
#   make check GRADLE_ARGS="--no-build-cache --no-configuration-cache --rerun-tasks"
GRADLE_ARGS ?=

# check and check-changed run at most this many Gradle workers: the processors, but no more than 4
# (bin/check-workers.sh). Every service's container suites and PIT run at once, each with its own
# containers and test JVM. With Gradle's default of one worker per processor, a from-scratch check on a
# 10-processor, 16 GB machine starved Docker and failed at container start-up; with 4 it passed
# (docs/agents/harness.md, Caches). To choose the count: make check CHECK_WORKERS=8
CHECK_WORKERS ?=
WORKERS = $(if $(strip $(CHECK_WORKERS)),$(strip $(CHECK_WORKERS)),$(shell bin/check-workers.sh))

# Rewrites every backend and website source file to the project format.
fmt:
	./gradlew spotlessApply $(GRADLE_ARGS)

# Format check, compile checks, style, unit and architecture tests. No containers.
fast:
	./gradlew fast $(GRADLE_ARGS)

# fast, plus container tests and the coverage, mutation and compatibility gates. Needs Docker.
check:
	./gradlew check --max-workers=$(WORKERS) $(GRADLE_ARGS)

# check on the included builds this branch changes since origin/main, plus the repository-wide
# checks; the full check when a shared build file or contract changed (bin/check-changed.sh).
check-changed:
	bin/check-changed.sh --max-workers=$(WORKERS) $(GRADLE_ARGS)

# A new Ops Console key for an operator (ADR-0025): 32 random bytes in base64url, and the entry to add to
# exchange-service's OPS_OPERATORS, which holds only the key's SHA-256. Give the key to the operator
# and keep no copy.
#   make operator-key NAME=ops-alice
operator-key:
	@test -n "$(NAME)" || { echo "Give the operator's name: make operator-key NAME=<name>" >&2; exit 1; }
	@key=$$(openssl rand 32 | base64 | tr '+/' '-_' | tr -d '=\n') && \
	hash=$$(printf %s "$$key" | shasum -a 256 | cut -d' ' -f1) && \
	echo "Key for $(NAME), to give to the operator: $$key" && \
	echo "Entry to add to OPS_OPERATORS (comma-separated): $(NAME):$$hash"
