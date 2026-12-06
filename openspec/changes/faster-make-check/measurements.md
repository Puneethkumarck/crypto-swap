# Measurements (#143)

Every run is `make check GRADLE_ARGS="--rerun-tasks --profile"` from the repository root, Gradle 9.9.3, configuration cache reused, with the additions the table lists: `--continue` from run 2 on (so a failed task does not stop the others), and `--max-workers=4` by hand in run 3. Runs 1 to 3 are on `main`'s tree at 8de89d08; run 4 adds this branch's `Makefile` cap; run 5 adds PIT's threads (2 on this machine). Times are the `--profile` report's.

## Machine

Apple, 10 processors, 16 GB. Docker (OrbStack) may take 12.6 GB. During the runs swap held 16.2 to 18.9 GB of 17.4 to 20.5 GB, and the load average stayed at 47 to 76 with nothing building: iCloud Drive syncs `~/Documents`, which holds the checkout, and `cloudd`, `bird`, `fileproviderd` and `mds_stores` together held about 3 processors. The numbers below are from this machine in this state. They are not a quiet-machine benchmark.

## Runs

| Run | Settings | Result | Total |
| --- | --- | --- | --- |
| 1 | default (10 workers) | failed: `venue-service-client:test`, `VenueServiceClientTest.shouldRaiseAnyOtherErrorWithItsCode` (2 s read timeout, test took 5.5 s); Gradle started no new task after it, so venue-service's container suites did not run | 23m13s |
| 2 | default, `--continue` | failed: 8 container test tasks in all five services; root causes Kafka and MySQL containers not starting in time (`ContainerLaunchException`, "Timed out waiting for log output"), then context failures | 35m41s |
| 3 | `--continue --max-workers=4` | passed | 24m38s |
| 4 | `make check` with the cap (4), `--continue` | passed | 25m38s |
| 5 | run 4 plus PIT `threads = 2` in every service | passed | 22m51s |

### Ten slowest tasks

Run 2 (default; inflated by the failures):

| Task | Time |
| --- | --- |
| `:exchange-service:businessTest` | 31m09s |
| `:custody-service:businessTest` | 27m44s |
| `:exchange-service:integrationTest` | 25m21s |
| `:venue-service:integrationTest` | 20m04s |
| `:venue-service:businessTest` | 18m56s |
| `:custody-service:integrationTest` | 16m30s |
| `:compliance-service:businessTest` | 16m16s |
| `:compliance-service:integrationTest` | 14m48s |
| `:exchange-service:pitest` | 12m35s |
| `:ledger-service:businessTest` | 12m02s |

Run 1 (default, stopped early): `:exchange-service:businessTest` 18m36s, `:exchange-service:integrationTest` 14m39s, `:custody-service:businessTest` 14m15s, `:ledger-service:integrationTest` 9m19s, `:custody-service:integrationTest` 8m49s, `:exchange-service:pitest` 8m49s, `:ledger-service:businessTest` 8m28s, `:compliance-service:businessTest` 7m46s, `:compliance-service:integrationTest` 7m22s, `:custody-service:pitest` 5m51s.

Run 3 (cap 4):

| Task | Time |
| --- | --- |
| `:exchange-service:businessTest` | 18m45s |
| `:custody-service:businessTest` | 13m30s |
| `:exchange-service:integrationTest` | 12m53s |
| `:venue-service:businessTest` | 7m43s |
| `:exchange-service:pitest` | 7m05s |
| `:venue-service:integrationTest` | 6m11s |
| `:compliance-service:integrationTest` | 5m32s |
| `:exchange-service:test` | 5m10s |
| `:compliance-service:jacocoTestCoverageVerification` | 4m54s |
| `:ledger-service:integrationTest` | 4m11s |

Run 4 (`make check`, cap 4): `:exchange-service:businessTest` 17m15s, `:exchange-service:integrationTest` 12m51s, `:custody-service:businessTest` 11m03s, `:exchange-service:pitest` 8m15s, `:venue-service:businessTest` 7m25s, `:compliance-service:businessTest` 6m52s, `:compliance-service-api:test` 6m48s, `:custody-service:pitest` 5m24s, `:venue-service:integrationTest` 4m53s, `:ledger-service:businessTest` 4m49s.

Run 5 (cap and PIT threads): `:exchange-service:integrationTest` 19m06s, `:exchange-service:businessTest` 18m03s, `:custody-service:businessTest` 9m10s, `:compliance-service:businessTest` 7m54s, `:venue-service:businessTest` 7m12s, `:venue-service:integrationTest` 4m43s, `:ledger-service:businessTest` 4m39s, `:custody-service:integrationTest` 4m26s, `:exchange-service:pitest` 3m09s, `:compliance-service:integrationTest` 2m47s. PIT in run 4 against run 5: exchange-service 8m15s to 3m09s.

No run passed with Gradle's default worker count, so there is no passing baseline: runs 1 and 2 are the baseline, and their times are inflated by the failures. The spread between two runs with the same settings (3 and 4) was 1 min; run 5 is 1.8 min below the faster of them. A warm `make check` (the `/issue-to-pr` gate) is the gate run of the pull request.

`make fast` passed on the branch after each change.

## Mutations

Each service's `mutations.xml`, compared row by row (class, method, line, mutator, index, description, status):

| Service | Mutations | Score, runs 2 to 5 | Rows differing, run 2 (default) vs run 3 (cap) | Rows differing, run 3 vs run 4 (both cap) | Rows differing, run 3 vs run 5 (cap and threads) |
| --- | --- | --- | --- | --- | --- |
| exchange-service | 1330 | 89.4% | 0 | 0 | 0 |
| compliance-service | 66 | 93.9% | 0 | 0 | 0 |
| venue-service | 385 | 88.3% | 0 | 0 | 0 |
| custody-service | 630 | 95.7% | 0 | 1 | 1 |
| ledger-service | 89 | 92.1% | 0 | 0 | 0 |

The one difference: custody-service, `DepositAddressService.assignOrWait`, line 70, `NegateConditionalsMutator`, `TIMED_OUT` in runs 2 and 3 and `KILLED` in runs 4 and 5. Runs 2 (default) and 3 (cap) agree on it, and runs 3 and 4 have the same settings, so it is PIT's timeout under load, not the cap. Both statuses count as detected, so the score is the same in every run (PIT counts `TIMED_OUT` as killed). The mutation threshold (70) is unchanged.

## Candidates

| Candidate | Decision | Evidence |
| --- | --- | --- |
| Worker cap for `check` (not in the issue's list) | Kept | Default failed twice from scratch (runs 1, 2); the cap passed three times (runs 3 to 5). Not claimed as faster on its own: the default's total varied by 12 min on one tree |
| PIT `threads` | Kept: `max(1, min(2, processors / 2))` | Run 5: 22m51s against 24m38s and 25m38s; exchange-service's `pitest` 8m15s to 3m09s; same mutations and score. Four threads were not tried |
| PIT incremental analysis | Dropped | gradle-pitest-plugin 1.19.0: `historyInputLocation` is `@Internal` and, with `enableDefaultIncrementalAnalysis`, no `historyOutputLocation` is set, so `build/pitHistory.txt` is neither an input nor an output; the build cache can store a result that depended on a history its key does not include. CI starts with no history |
| Unit-test `maxParallelForks` | Dropped, not run | Gradle bounds forks by the worker count, so under the cap they take slots from the container suites; the slowest unit-test task (exchange-service `test`, 2m38s to 5m10s) is off the critical path |
| Daemon heap (`org.gradle.jvmargs`) | Dropped, not run | No heap-exhaustion line in the daemon log over the four runs; memory (swap full) is what runs short |

## Where the time is (follow-ups)

exchange-service's `businessTest` is the critical path in every run. In run 3 its 16 classes took 773 s together, of a task of 1125 s; `integrationTest`'s 84 classes took 534 s of 773 s.

- Eight business test classes wait a fixed 5 s `QUIET` period, 37 times: 185 s of the critical path: #145.
- 352 s of `businessTest` and 239 s of `integrationTest` are in no class's time. A class's time includes the start of the Spring context and containers it loads (below), so these seconds are the test JVM's start, JaCoCo and the gaps between classes; not followed up.
- Each of exchange-service's 16 business test classes starts its own Spring context and its own MySQL, Kafka and Temporal containers: 412 s of starts in `businessTest` (custody-service: 12 contexts, 371 s). One shared context would save up to about 385 s: #144.
- Tests that fail under load: venue-service-client's 2 s read timeout (run 1), Kafka and MySQL start-up timeouts (run 2): #146.
