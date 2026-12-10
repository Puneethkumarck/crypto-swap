package com.cryptoswap.exchange.test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;

public final class KafkaTestTopic implements AutoCloseable {

  private static final Duration POLL = Duration.ofMillis(200);
  private static final Duration READ_TO_END = Duration.ofSeconds(10);

  private final KafkaConsumer<String, String> consumer;
  private final List<ConsumerRecord<String, String>> seen = new ArrayList<>();

  public KafkaTestTopic(String bootstrapServers, String topic) {
    this.consumer = new KafkaConsumer<>(Map.of(
      ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID()),
      new StringDeserializer(), new StringDeserializer());
    var partitions = Objects.requireNonNull(consumer.partitionsFor(topic, Duration.ofSeconds(10)),
      () -> "No topic " + topic).stream()
      .map(partition -> new TopicPartition(topic, partition.partition()))
      .toList();
    consumer.assign(partitions);
    consumer.seekToBeginning(partitions);
  }

  public List<ConsumerRecord<String, String>> await(Predicate<ConsumerRecord<String, String>> matching, int count,
    Duration atMost) {
    Awaitility.await().atMost(atMost).pollInterval(Duration.ZERO).until(() -> {
      poll();
      return seen.stream().filter(matching).count() >= count;
    });
    return matching(matching);
  }

  public List<ConsumerRecord<String, String>> readToEnd(Predicate<ConsumerRecord<String, String>> matching) {
    var ends = consumer.endOffsets(consumer.assignment(), READ_TO_END);
    Awaitility.await().atMost(READ_TO_END).pollInterval(Duration.ZERO).until(() -> {
      poll();
      return ends.entrySet().stream().allMatch(end -> consumer.position(end.getKey()) >= end.getValue());
    });
    return matching(matching);
  }

  public List<ConsumerRecord<String, String>> readFor(Predicate<ConsumerRecord<String, String>> matching,
    Duration duration) {
    var end = System.nanoTime() + duration.toNanos();
    while (System.nanoTime() < end) {
      poll();
    }
    return matching(matching);
  }

  private void poll() {
    consumer.poll(POLL).forEach(seen::add);
  }

  private List<ConsumerRecord<String, String>> matching(Predicate<ConsumerRecord<String, String>> matching) {
    return seen.stream().filter(matching).toList();
  }

  @Override
  public void close() {
    consumer.close();
  }
}
