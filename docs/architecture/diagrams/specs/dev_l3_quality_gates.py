from svgkit import Board

d = Board("Development · Level 3 · Quality gates",
          "Each card is one Gradle task; a failing task fails the gate. Tasks in one group run in parallel, in no order.",
          col_headers=["make fast", "no containers", "make check adds", "needs Docker"])
d.LANE_LABEL = 126
d.lane("MK", "gear", "Entry points", "c", "make targets")
d.lane("R", "check", "Repository-wide", "e", "Root build")
d.lane("S", "service", "Each service build", "e", "Gradle included build")
d.lane("W", "browser", "website", "e", "Gradle included build, npm")


def gate(lane, col, text, kind="fast", color=None):
    d.card(lane, col, text, kind=kind, number=False, color=color)


d.card("MK", 0, "make fast: ./gradlew fast", kind="pipeline", span=2, number=False)
d.card("MK", 0, "make check: ./gradlew check, at most 4 workers. Runs every fast step too", kind="pipeline",
       span=4, number=False)

gate("R", 0, "verifyVersionPins: a version pinned outside the root")
gate("R", 0, "verifySharedArchitectureRules: shared rules not applied")
gate("R", 1, "verifyNoFixedTestPorts: a test fixes a port")
gate("R", 1, "verifyCommentRule: rule drifts from its samples")

gate("S", 0, "spotlessCheck: Java not in the project format")
gate("S", 0, "compileJava with Error Prone, NullAway, -Werror")
gate("S", 0, "Checkstyle, comment rule")
gate("S", 1, "test: unit tests, Workflow tests, replay, jqwik Ledger properties")
gate("S", 1, "architectureTest: ArchUnit")
gate("S", 2, "integrationTest: Testcontainers MySQL, Kafka, Temporal, WireMock", kind="check")
gate("S", 2, "businessTest: service on a random port", kind="check")
gate("S", 2, "japicmp on each -api module: SKIPPED, no baseline", kind="check · skipped", color="n")
gate("S", 3, "jacocoTestCoverageVerification: 80% line, 70% branch", kind="check")
gate("S", 3, "pitest on domain: 70%", kind="check")

gate("W", 0, "prettierCheck")
gate("W", 0, "eslint: action-secret rule, no direct fetch")
gate("W", 1, "typecheck: tsc --noEmit")
gate("W", 1, "unitTest: Vitest, client drift, design tokens, axe")
gate("W", 2, "nextBuild: next build", kind="check")
