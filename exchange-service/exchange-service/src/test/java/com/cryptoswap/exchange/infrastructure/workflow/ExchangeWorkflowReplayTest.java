package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.temporal.api.enums.v1.EventType;
import io.temporal.common.WorkflowExecutionHistory;
import io.temporal.testing.WorkflowReplayer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ExchangeWorkflowReplayTest {

  static final String HISTORIES = "workflow-histories";

  private static final Set<EventType> CLOSE_EVENTS = Set.of(
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_COMPLETED,
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_FAILED,
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_TIMED_OUT,
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_CANCELED,
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_TERMINATED,
    EventType.EVENT_TYPE_WORKFLOW_EXECUTION_CONTINUED_AS_NEW);

  @ParameterizedTest(name = "{0}")
  @MethodSource("histories")
  void shouldReplayTheRecordedHistoryOnTheCurrentWorkflow(String history) {
    // given
    var recorded = read(history);

    // when
    var failure = catchThrowable(() -> WorkflowReplayer.replayWorkflowExecution(recorded, ExchangeWorkflowImpl.class));

    // then
    assertThat(failure).isNull();
  }

  @Test
  void shouldKeepAWorkflowThatIsStillRunningAmongTheHistories() {
    // given
    var lastEvents = histories().map(history -> read(history).getLastEvent().getEventType()).toList();

    // when
    var running = lastEvents.stream().filter(event -> !CLOSE_EVENTS.contains(event)).count();

    // then
    assertThat(running).isPositive();
  }

  static Stream<String> histories() {
    try (var files = Files.list(directory())) {
      List<String> names = files.map(path -> path.getFileName().toString())
        .filter(name -> name.endsWith(".json"))
        .sorted()
        .toList();
      assertThat(names).as("histories under %s", HISTORIES).isNotEmpty();
      return names.stream();
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private static WorkflowExecutionHistory read(String history) {
    try {
      return WorkflowExecutionHistory.fromJson(Files.readString(directory().resolve(history)));
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private static Path directory() {
    var resource = Objects.requireNonNull(ExchangeWorkflowReplayTest.class.getClassLoader().getResource(HISTORIES),
      HISTORIES + " is not on the test classpath");
    try {
      return Path.of(resource.toURI());
    } catch (URISyntaxException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
