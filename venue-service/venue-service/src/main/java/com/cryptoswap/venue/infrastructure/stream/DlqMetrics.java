package com.cryptoswap.venue.infrastructure.stream;

import com.cryptoswap.venue.api.model.VenueTopics;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// messaging.dlq.messages, tagged queue=<dead-letter topic>: how many records each dead-letter topic
// holds, refreshed every application.dlq-metrics.refresh (a minute). The alert on a non-empty dead-letter topic reads it (ADR-0014). A
// topic that does not exist yet holds none; a read that fails keeps the last value, so a broker hiccup
// never clears the alert.
@Slf4j
@Component
class DlqMetrics {

  static final String GAUGE = "messaging.dlq.messages";
  private static final Duration ADMIN_TIMEOUT = Duration.ofSeconds(10);

  private final KafkaAdmin kafkaAdmin;
  private final Map<String, AtomicLong> depths = new ConcurrentHashMap<>();

  DlqMetrics(KafkaAdmin kafkaAdmin, MeterRegistry meterRegistry,
    @Value("${application.resource-name-prefix}") String prefix) {
    this.kafkaAdmin = kafkaAdmin;
    for (var topic : List.of(prefix + VenueTopics.WATCH_DEPOSIT_COMMANDS_DLQ)) {
      var depth = new AtomicLong();
      depths.put(topic, depth);
      Gauge.builder(GAUGE, depth, AtomicLong::get).tag("queue", topic).register(meterRegistry);
    }
  }

  @Scheduled(fixedDelayString = "${application.dlq-metrics.refresh}")
  void refresh() {
    try (var admin = Admin.create(kafkaAdmin.getConfigurationProperties())) {
      depths.forEach((topic, depth) -> depthOf(admin, topic).ifPresent(depth::set));
    } catch (KafkaException e) {
      log.warn("Dead-letter depths not refreshed reason={}", e.getMessage());
    }
  }

  private static OptionalLong depthOf(Admin admin, String topic) {
    try {
      var description = admin.describeTopics(List.of(topic)).allTopicNames()
        .get(ADMIN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS).get(topic);
      if (description == null) {
        return OptionalLong.of(0);
      }
      var partitions = description.partitions().stream()
        .map(partition -> new TopicPartition(topic, partition.partition()))
        .toList();
      var earliest = offsets(admin, partitions, OffsetSpec.earliest());
      var latest = offsets(admin, partitions, OffsetSpec.latest());
      return OptionalLong.of(partitions.stream()
        .mapToLong(partition -> latest.getOrDefault(partition, 0L) - earliest.getOrDefault(partition, 0L)).sum());
    } catch (ExecutionException e) {
      if (e.getCause() instanceof UnknownTopicOrPartitionException) {
        return OptionalLong.of(0);
      }
      log.warn("Dead-letter depth not read topic={} reason={}", topic, e.getMessage());
      return OptionalLong.empty();
    } catch (TimeoutException e) {
      log.warn("Dead-letter depth not read in time topic={}", topic);
      return OptionalLong.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return OptionalLong.empty();
    }
  }

  private static Map<TopicPartition, Long> offsets(Admin admin, List<TopicPartition> partitions, OffsetSpec spec)
    throws ExecutionException, InterruptedException, TimeoutException {
    var request = partitions.stream().collect(Collectors.toMap(Function.identity(), partition -> spec));
    return admin.listOffsets(request).all().get(ADMIN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS).entrySet().stream()
      .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().offset()));
  }
}
