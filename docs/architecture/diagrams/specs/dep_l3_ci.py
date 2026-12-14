from svgkit import Stack

d = Stack("Deployment · Level 3 · CI",
          "Read top to bottom: each layer opens connections to the one below. The workstation gate has the same shape.")

d.layer(1, "People", [
    dict(col=0, span=4, icon="person", name="Maintainer or agent", tech="[Persona: employee, agent]",
         desc="Squash-merges a pull request", color="n"),
], height=80)
d.via("squash merge", [("push to main", "a")])
d.layer(2, "GitHub", [
    dict(col=0, span=4, icon="api", name="crypto-swap main", tech="[Repository branch]",
         desc="Each push starts one run", color="a"),
    dict(col=4, span=4, icon="database", name="Actions cache", tech="[Store]",
         chips=["Gradle User Home", "~/.npm"], color="b"),
    dict(col=8, span=4, icon="outbox", name="Artifact reports", tech="[Store]",
         desc="Uploaded when the job fails; kept 7 days", color="b"),
], groups=[("GitHub [Provider]", 0, 12)], height=96)
d.via("opened by the build below", [("checkout · HTTPS", "a"), ("restore and save · HTTPS", "b"),
                                           ("upload on failure", "b")])
d.layer(3, "ubuntu-latest runner", [
    dict(col=0, span=12, icon="gear", name="Gradle, make check", tech="[Process, at most 4 workers]",
         desc="Temurin JDK 25 and Node from gradle.properties. Forks the test JVMs below.",
         chips=["deps and toolchains → registries"], color="a"),
], height=104)
d.via("forks", [("one test JVM per test task", "a")])
d.layer(4, "ubuntu-latest runner", [
    dict(col=0, span=12, icon="service", name="Test JVMs", tech="[One per test task]",
         desc="Spring contexts of the 5 services. WireMock stands in for the vendors.",
         chips=["WireMock on a dynamic port", "starts containers → Docker API"], color="a"),
], height=104)
d.via("random host ports", [("JDBC", "b"), ("Kafka binder", "d"), ("gRPC worker, client", "d")])
d.layer(5, "Docker on the runner", [
    dict(col=0, span=4, icon="database", name="mysql 8.4", tech="[Store]",
         chips=["one per suite"], color="b"),
    dict(col=4, span=4, icon="queue", name="apache/kafka 4.4.0", tech="[Platform]",
         chips=["one per suite"], color="d"),
    dict(col=8, span=4, icon="workflow", name="temporalio/temporal", tech="[Platform: dev server, 1.10.1]",
         chips=["exchange-service only"], color="d"),
], groups=[("Testcontainers", 0, 12)], height=80)
d.via("HTTPS", [("Docker pulls pinned tags", "n"), ("Gradle fetches dependencies", "n")])
d.layer(6, "Registries", [
    dict(col=0, span=6, icon="cloud", name="Docker Hub", tech="[External system: image registry]",
         color="n", external=True),
    dict(col=6, span=6, icon="cloud", name="Package registries", tech="[External systems]",
         desc="Maven Central, Gradle Plugin Portal, npm registry, JDK and Node downloads",
         color="n", external=True),
], height=96)
