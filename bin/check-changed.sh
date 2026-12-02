#!/usr/bin/env bash
# `make check-changed`: `check` on the included builds this branch changes since it left
# origin/main, plus the repository-wide checks. A change to a shared build file, the platform
# build, or a service's -api or -client module (which other builds compile against) runs the
# full `check`, as does a change to the OpenAPI document the website's client is made from.
# Documentation and OpenSpec changes alone run only the repository-wide checks.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

base=$(git merge-base HEAD origin/main)
changed=$({ git diff --name-only "$base"; git ls-files --others --exclude-standard; } | sort -u)

if grep -qE '^(gradle\.properties|settings\.gradle|build\.gradle|gradlew|gradle/|config/|platform/)|^[^/]+/[^/]+-(api|client)/|^exchange-service/openapi/' <<<"$changed"; then
  echo "check-changed: a shared build file or contract changed, so this is the full check" >&2
  exec ./gradlew check "$@"
fi

tasks=(verifyVersionPins verifySharedArchitectureRules verifyNoFixedTestPorts)
for build in $(sed -n "s/^includeBuild '\(.*\)'/\1/p" settings.gradle); do
  if grep -q "^$build/" <<<"$changed"; then
    tasks+=(":$(basename "$build"):check")
  fi
done
echo "check-changed: ${tasks[*]}" >&2
exec ./gradlew "${tasks[@]}" "$@"
