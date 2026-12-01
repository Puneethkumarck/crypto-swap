package com.cryptoswap.compliance.test;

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

// Reads one topic from its beginning, in a consumer group of its own, so a test sees every record on it whatever
// the service's own consumers do.
public final class KafkaTestTopic implements AutoCloseable {

  private static final Duration POLL = Duration.ofMillis(200);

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

  // The records that match, once at least `count` of them have arrived.
  public List<ConsumerRecord<String, String>> await(Predicate<ConsumerRecord<String, String>> matching, int count,
    Duration atMost) {
    Awaitility.await().atMost(atMost).pollInterval(Duration.ZERO).until(() -> {
      poll();
      return seen.stream().filter(matching).count() >= count;
    });
    return matching(matching);
  }

  // The records that match after the topic has been read for the given time; for asserting that none, or no more,
  // arrive.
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
