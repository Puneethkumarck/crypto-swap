.PHONY: fmt fast check

# Testcontainers does not follow the Docker CLI context (OrbStack, Colima, Rancher).
# When DOCKER_HOST is not set, give it the endpoint of the active context.
ifndef DOCKER_HOST
DOCKER_CONTEXT_HOST := $(shell docker context inspect --format '{{.Endpoints.docker.Host}}' 2>/dev/null)
ifneq ($(DOCKER_CONTEXT_HOST),)
export DOCKER_HOST := $(DOCKER_CONTEXT_HOST)
endif
endif

# Rewrites every backend source file to the project format.
fmt:
	./gradlew spotlessApply

# Format check, compile checks, style, unit and architecture tests. No containers.
fast:
	./gradlew fast

# fast, plus container tests and the coverage, mutation and compatibility gates. Needs Docker.
check:
	./gradlew check
