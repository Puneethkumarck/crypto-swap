package com.cryptoswap.exchange.common;

import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.google.protobuf.util.Durations;
import com.google.protobuf.util.Timestamps;
import io.grpc.StatusRuntimeException;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;

public final class SettledExchange implements AutoCloseable {

  public static final Duration TIMER_HORIZON = Duration.ofSeconds(5);

  private static final Duration RELAY_INTERVAL = Duration.ofMillis(200);
  private static final long ADMIN_TIMEOUT_SECONDS = 10;
  private static final long NO_PARTITION_ASSIGNED = -1;
  private static final List<String> SERVICE_GROUPS = List.of("exchange-service", "exchange-service-notifier");
  private static final String UNRELAYED_OUTBOX_RECORDS = """
    select count(*) from exchange_outbox_record where status not in ('COMPLETED', 'FAILED')""";

  private final Admin admin;
  private final WorkflowClient workflowClient;
  private final JdbcTemplate jdbcTemplate;

  public SettledExchange(String kafkaBrokers, WorkflowClient workflowClient, JdbcTemplate jdbcTemplate) {
    this.admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaBrokers));
    this.workflowClient = workflowClient;
    this.jdbcTemplate = jdbcTemplate;
  }

  public void await(ExchangeResponse exchange, Duration patience) {
    var previous = new AtomicReference<Snapshot>();
    var failedPass = new AtomicReference<Exception>();
    try {
      Awaitility.await().atMost(patience).pollDelay(Duration.ZERO).pollInterval(RELAY_INTERVAL).until(() -> {
        Snapshot current;
        try {
          current = snapshot(exchange.exchangeId());
        } catch (ExecutionException | TimeoutException | StatusRuntimeException e) {
          failedPass.set(e);
          previous.set(null);
          return false;
        }
        failedPass.set(null);
        var before = previous.getAndSet(current);
        return current.idle() && current.equals(before);
      });
    } catch (ConditionTimeoutException e) {
      throw new AssertionError("Exchange %s did not settle within %s: %s".formatted(exchange.exchangeId(), patience,
        lastPass(previous.get(), failedPass.get())), e);
    }
  }

  private static String lastPass(@Nullable Snapshot last, @Nullable Exception failed) {
    if (failed != null) {
      return "the last pass could not read the Exchange's state (%s)".formatted(failed);
    }
    if (last == null) {
      return "no pass finished";
    }
    return "%s; last seen %s".formatted(last.unsettled(), last);
  }

  @Override
  public void close() {
    admin.close();
  }

  private Snapshot snapshot(UUID exchangeId) throws ExecutionException, InterruptedException, TimeoutException {
    var lag = lagByGroup();
    var workflow = workflow(exchangeId);
    var unrelayed = jdbcTemplate.queryForObject(UNRELAYED_OUTBOX_RECORDS, Long.class);
    return new Snapshot(lag, workflow, unrelayed == null ? 0 : unrelayed, publishedRecords());
  }

  private Map<String, Long> lagByGroup() throws ExecutionException, InterruptedException, TimeoutException {
    var groups = admin.describeConsumerGroups(SERVICE_GROUPS).all().get(ADMIN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    var lag = new HashMap<String, Long>();
    for (var group : groups.values()) {
      var assigned = group.members().stream()
        .flatMap(member -> member.assignment().topicPartitions().stream())
        .toList();
      var committed = admin.listConsumerGroupOffsets(group.groupId()).partitionsToOffsetAndMetadata()
        .get(ADMIN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
      if (assigned.isEmpty()) {
        lag.put(group.groupId(), NO_PARTITION_ASSIGNED);
        continue;
      }
      var ends = endOffsets(assigned);
      lag.put(group.groupId(), assigned.stream()
        .mapToLong(partition -> ends.get(partition) - committedOffset(committed.get(partition)))
        .sum());
    }
    return lag;
  }

  private static long committedOffset(OffsetAndMetadata committed) {
    return committed == null ? 0 : committed.offset();
  }

  private long publishedRecords() throws ExecutionException, InterruptedException, TimeoutException {
    var topics = admin.describeTopics(admin.listTopics().names().get(ADMIN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
      .allTopicNames().get(ADMIN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    var partitions = topics.values().stream()
      .flatMap(topic -> topic.partitions().stream()
        .map(partition -> new TopicPartition(topic.name(), partition.partition())))
      .toList();
    return endOffsets(partitions).values().stream().mapToLong(Long::longValue).sum();
  }

  private Map<TopicPartition, Long> endOffsets(List<TopicPartition> partitions)
    throws ExecutionException, InterruptedException, TimeoutException {
    var latest = partitions.stream().collect(Collectors.toMap(Function.identity(), partition -> OffsetSpec.latest()));
    return admin.listOffsets(latest).all().get(ADMIN_TIMEOUT_SECONDS, TimeUnit.SECONDS).entrySet().stream()
      .collect(Collectors.toMap(Map.Entry::getKey, end -> end.getValue().offset()));
  }

  private WorkflowState workflow(UUID exchangeId) {
    var description = workflowClient.getWorkflowServiceStubs().blockingStub()
      .describeWorkflowExecution(DescribeWorkflowExecutionRequest.newBuilder()
        .setNamespace(workflowClient.getOptions().getNamespace())
        .setExecution(WorkflowExecution.newBuilder().setWorkflowId(exchangeId.toString()))
        .build());
    var info = description.getWorkflowExecutionInfo();
    return new WorkflowState(info.getStatus(), info.getHistoryLength(), description.getPendingActivitiesCount(),
      description.hasPendingWorkflowTask(), timersDueSoon(exchangeId));
  }

  private long timersDueSoon(UUID exchangeId) {
    var due = new HashMap<String, Instant>();
    for (var event : workflowClient.fetchHistory(exchangeId.toString()).getHistory().getEventsList()) {
      switch (event.getEventType()) {
        case EVENT_TYPE_TIMER_STARTED -> due.put(event.getTimerStartedEventAttributes().getTimerId(), dueAt(event));
        case EVENT_TYPE_TIMER_FIRED -> due.remove(event.getTimerFiredEventAttributes().getTimerId());
        case EVENT_TYPE_TIMER_CANCELED -> due.remove(event.getTimerCanceledEventAttributes().getTimerId());
        default -> {
        }
      }
    }
    var horizon = Instant.now().plus(TIMER_HORIZON);
    return due.values().stream().filter(at -> at.isBefore(horizon)).count();
  }

  private static Instant dueAt(HistoryEvent timerStarted) {
    var startedAt = Instant.ofEpochMilli(Timestamps.toMillis(timerStarted.getEventTime()));
    return startedAt.plusMillis(Durations.toMillis(timerStarted.getTimerStartedEventAttributes()
      .getStartToFireTimeout()));
  }

  private record WorkflowState(WorkflowExecutionStatus status, long historyLength, int pendingActivities,
    boolean pendingWorkflowTask, long timersDueSoon) {

    boolean idle() {
      return unsettled().isEmpty();
    }

    List<String> unsettled() {
      if (status != WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING) {
        return List.of();
      }
      var unsettled = new ArrayList<String>();
      if (pendingActivities > 0) {
        unsettled.add("%d Activities pending".formatted(pendingActivities));
      }
      if (pendingWorkflowTask) {
        unsettled.add("a Workflow task pending");
      }
      if (timersDueSoon > 0) {
        unsettled.add("%d timers due within %s".formatted(timersDueSoon, TIMER_HORIZON));
      }
      return unsettled;
    }
  }

  private record Snapshot(Map<String, Long> lagByGroup, WorkflowState workflow, long unrelayedOutboxRecords,
    long publishedRecords) {

    boolean idle() {
      return lagByGroup.values().stream().allMatch(lag -> lag == 0) && workflow.idle()
        && unrelayedOutboxRecords == 0;
    }

    String unsettled() {
      var unsettled = new ArrayList<String>();
      lagByGroup.forEach((group, lag) -> {
        if (lag == NO_PARTITION_ASSIGNED) {
          unsettled.add("consumer group %s has no partition assigned".formatted(group));
        } else if (lag != 0) {
          unsettled.add("consumer group %s has %d records to consume".formatted(group, lag));
        }
      });
      unsettled.addAll(workflow.unsettled());
      if (unrelayedOutboxRecords > 0) {
        unsettled.add("%d outbox records still to relay".formatted(unrelayedOutboxRecords));
      }
      return unsettled.isEmpty() ? "idle, but something moved since the pass before" : String.join(", ", unsettled);
    }
  }
}
