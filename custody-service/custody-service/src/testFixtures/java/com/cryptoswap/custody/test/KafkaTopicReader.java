package com.cryptoswap.custody.test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.serialization.StringDeserializer;

public final class KafkaTopicReader implements AutoCloseable {

  private static final Duration POLL = Duration.ofMillis(200);

  private final KafkaConsumer<String, String> consumer;

  public KafkaTopicReader(String bootstrapServers, String topic) {
    createIfAbsent(bootstrapServers, topic);
    consumer = new KafkaConsumer<>(Map.of(
      ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ConsumerConfig.GROUP_ID_CONFIG, "test-reader-" + UUID.randomUUID(),
      ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false),
      new StringDeserializer(), new StringDeserializer());
    var partitions = consumer.partitionsFor(topic).stream()
      .map(info -> new TopicPartition(topic, info.partition()))
      .toList();
    consumer.assign(partitions);
    consumer.seekToEnd(partitions);
    partitions.forEach(consumer::position);
  }

  public List<ConsumerRecord<String, String>> readFor(Duration wait) {
    var records = new ArrayList<ConsumerRecord<String, String>>();
    var until = Instant.now().plus(wait);
    while (Instant.now().isBefore(until)) {
      consumer.poll(POLL).forEach(records::add);
    }
    return records;
  }

  public List<ConsumerRecord<String, String>> read(int count, Duration wait) {
    var records = new ArrayList<ConsumerRecord<String, String>>();
    var until = Instant.now().plus(wait);
    while (records.size() < count && Instant.now().isBefore(until)) {
      consumer.poll(POLL).forEach(records::add);
    }
    return records;
  }

  @Override
  public void close() {
    consumer.close();
  }

  private static void createIfAbsent(String bootstrapServers, String topic) {
    try (var admin = AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers))) {
      admin.createTopics(Set.of(new NewTopic(topic, 1, (short) 1))).all().get();
    } catch (ExecutionException e) {
      if (!(e.getCause() instanceof TopicExistsException)) {
        throw new IllegalStateException("Could not create " + topic, e);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
