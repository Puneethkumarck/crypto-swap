#!/usr/bin/env bash
# Prints the Gradle worker count for `make check` and `make check-changed`: the processors this
# process may use, but no more than 4 (docs/agents/harness.md, Caches). It never prints more than
# Gradle's own default, which is the processors the JVM sees: those the process may run on, and in
# a container no more than its CPU quota.
set -euo pipefail

cap=4
cpu_max=${CHECK_WORKERS_CPU_MAX_FILE:-/sys/fs/cgroup/cpu.max}

n=$(nproc 2>/dev/null || getconf _NPROCESSORS_ONLN 2>/dev/null || echo 1)

# A cgroup v2 CPU quota: "<quota> <period>", or "max <period>" for none.
if [[ -r $cpu_max ]]; then
  read -r quota period <"$cpu_max"
  if [[ $quota != max ]]; then
    allowed=$(((quota + period - 1) / period))
    if ((allowed < n)); then n=$allowed; fi
  fi
fi

if ((n < 1)); then n=1; fi
if ((n < cap)); then echo "$n"; else echo "$cap"; fi
