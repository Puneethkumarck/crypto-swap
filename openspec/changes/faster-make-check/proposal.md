# Proposal

## Why

`make check` is the one heavy build of each `/issue-to-pr` run, and on #33 it ran more than 12 minutes, most of it in exchange-service's PIT, integration and business tests (#143). The caches are already on, so the gain is in how the slow tasks run. Measured from scratch on `main` (`--rerun-tasks`), the build did not even pass on the 10-processor, 16 GB machine the agents use: every service's container suites and PIT ran at once, Docker ran short and containers failed to start (35.7 min, 8 failed test tasks).

## What Changes

- Measure a baseline on `main` with `make check GRADLE_ARGS="--rerun-tasks --profile"`, with the ten slowest tasks and the total.
- `make check` and `make check-changed` run Gradle with at most `CHECK_WORKERS` workers: the processors, but no more than 4. The same tree then passed from scratch (24.6 min). `make fast` keeps Gradle's default. `CHECK_WORKERS` can be set to use more.
- PIT runs on two threads (one below four processors), in every service: with the cap, the from-scratch total fell from 24m38s and 25m38s to 22m51s, with the same mutations and score.
- The other three candidates are dropped, each with its evidence: PIT incremental analysis (the plugin hides the history file from Gradle's inputs and outputs, so a cached result can come from an undeclared history; CI starts without history), unit-test forks (Gradle bounds forks by the worker limit, so they add nothing under the cap), and the daemon heap (no heap exhaustion in the daemon log; memory is the scarce resource).
- No test changes. Follow-up issues for the test-side gains, with measured times: exchange-service's business tests' fixed 5 s quiet waits, and the time spent outside test classes (context and container start-up).
- `docs/agents/harness.md` says what the build sets, why, and the measured effect.

## Capabilities

### New Capabilities

### Modified Capabilities
- `build-harness`: adds requirements that the full check bounds its concurrency by the processors and a cap, that PIT runs on two threads, and that speed settings never change what the gates decide.

## Impact

- `Makefile` (`CHECK_WORKERS`, `check`, `check-changed`) and `bin/check-workers.sh`.
- Each service's `pitest { }` block (`threads`), ledger-service and custody-service included, so the pull request waits for a human (step 8.3 of `/issue-to-pr`).
- `docs/agents/harness.md`: Commands and Caches.
- CI (`check.yml`) runs `make check` on a 4-processor runner, so its worker count stays 4, Gradle's default there.
- No production code, test or contract changes.
