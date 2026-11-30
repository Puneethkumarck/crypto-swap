# Tasks

## 1. The fixed-port check

- [x] 1.1 Add `verifyNoFixedTestPorts` to the root `build.gradle` as a dependency of `fast`, scanning test source sets for `DEFINED_PORT`, a WireMock port number, a `localhost`/`127.0.0.1` URL with a port, and a non-zero port setting; verify `./gradlew verifyNoFixedTestPorts` fails on today's `BusinessTest` (it names `DEFINED_PORT` and `localhost:8080` with file and line)
- [x] 1.2 Plant one violation per pattern in a throwaway test file (`httpPort = 4444`, `.port(4444)`, `new WireMockServer(4444)`, `http://127.0.0.1:4444`, a test `application-test.yml` with `server.port: 8080`); verify each is reported with file and line, then remove the file
- [x] 1.3 Keep the deliberate violations: move the rules into a `FixedTestPorts` class, add `config/fixed-test-ports/violating.txt` and `allowed.txt`, and make the task check itself against them first; verify a non-matching line added to `violating.txt` and a matching line added to `allowed.txt` each fail the task with the sample line named
- [x] 1.4 After the second review: match port numbers only (a name passes, so `DYNAMIC_PORT` and `WIRE_MOCK.port()` are allowed), cover WireMock's default constructors, `configureFor`, `setPort`, quoted keys and `${VAR:n}` URL defaults, strip comments outside string literals only, require a reason after `fixed-port-ok:`, scan test directories named `build`, and tag each violating sample with the rule that must report it; verify `./gradlew -q verifyNoFixedTestPorts` passes and fails when a sample is broken

## 2. Business tests on a random port

- [x] 2.1 Change `BusinessTest` to `RANDOM_PORT` with a `protected BusinessTest(int port)` constructor and a `serviceUrl` field; give `ServiceHealthBusinessTest` an `@Autowired` constructor taking `@LocalServerPort int port`; verify `verifyNoFixedTestPorts` passes and `./gradlew :exchange-service:exchange-service:businessTest --rerun-tasks` (through the root build) passes
- [x] 2.2 Remove the `mustRunAfter` and its comment from `exchange-service/exchange-service/build.gradle`; verify `make check GRADLE_ARGS="--no-build-cache --rerun-tasks"` exits 0 with the two suites free to overlap

## 3. Decision and docs

- [x] 3.1 Write `docs/adr/0016-random-ports-in-tests.md` (random service and WireMock ports, how a test learns each, the client URL from the injected port, considered options, consequences) and add "ADR-0016 refines this" to ADR-0010; verify the ADR names both ports, `@LocalServerPort`, one WireMock server per test JVM with `@DynamicPropertySource` (and why not a per-class `WireMockExtension`), and the ADR-0010 departure
- [x] 3.2 Update `docs/agents/harness.md`: drop the #51 sentence in "A new service" and the fixed-port remark in the `org.gradle.parallel` row, add `verifyNoFixedTestPorts` to the `make fast` row and to the always-executing tasks, and add random ports under "Where the service build differs from the standard"; verify `grep -n '#51\|8080\|4444' docs/agents/harness.md` finds no fixed-port precondition

## 4. Parallel runs

- [x] 4.1 Clone the branch into a scratch directory and run exchange-service's `integrationTest` and `businessTest` in both checkouts at the same time with `--no-build-cache --rerun-tasks`; verify both exit 0, both `businessTest` tasks executed, and their times overlap; keep the output for the pull request
- [x] 4.2 Run `make check` on the committed tree; verify it exits 0

## Workflow follow-up

- Review, record learnings, archive, open the pull request, merge and watch `main` (the `/work-issue` steps 4 to 8).
