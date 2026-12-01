package com.cryptoswap.ledger.test.kafka;

import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

// Publishes to and reads from the test Kafka container as another service would: JSON values and the Exchange ID
// as the key. Each read starts from the beginning of the topic and stops at its current end.
public class KafkaTestClient implements AutoCloseable {

  private static final Duration POLL = Duration.ofMillis(200);

  private final String bootstrapServers;
  private final ObjectMapper objectMapper;
  private final KafkaProducer<String, String> producer;

  public KafkaTestClient(String bootstrapServers, ObjectMapper objectMapper) {
    this.bootstrapServers = bootstrapServers;
    this.objectMapper = objectMapper;
    this.producer = new KafkaProducer<>(Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ProducerConfig.ACKS_CONFIG, "all"), new StringSerializer(), new StringSerializer());
  }

  public void send(String topic, String key, Object payload) {
    sendText(topic, key, objectMapper.writeValueAsString(payload));
  }

  public void sendText(String topic, String key, String value) {
    try {
      producer.send(new ProducerRecord<>(topic, key, value)).get(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while sending to " + topic, e);
    } catch (ExecutionException | TimeoutException e) {
      throw new IllegalStateException("Could not send to " + topic, e);
    }
  }

  // Every record on the topic with this key, oldest first.
  public List<ConsumerRecord<String, String>> records(String topic, String key) {
    return records(topic).stream().filter(record -> key.equals(record.key())).toList();
  }

  // The values of every record on the topic with this key, read as the given type, oldest first.
  public <T> List<T> values(String topic, String key, Class<T> type) {
    return records(topic, key).stream().map(record -> objectMapper.readValue(record.value(), type)).toList();
  }

  public List<ConsumerRecord<String, String>> records(String topic) {
    try (var consumer = new KafkaConsumer<>(Map.<String, Object>of(
      ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ConsumerConfig.GROUP_ID_CONFIG, "test-reader-" + UUID.randomUUID(),
      ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false), new StringDeserializer(), new StringDeserializer())) {
      var partitions = consumer.partitionsFor(topic, Duration.ofSeconds(10)).stream()
        .map(info -> new TopicPartition(topic, info.partition()))
        .toList();
      consumer.assign(partitions);
      consumer.seekToBeginning(partitions);
      var end = consumer.endOffsets(partitions);
      var found = new ArrayList<ConsumerRecord<String, String>>();
      while (partitions.stream()
        .anyMatch(partition -> consumer.position(partition) < end.getOrDefault(partition, 0L))) {
        consumer.poll(POLL).forEach(found::add);
      }
      return found;
    }
  }

  @Override
  public void close() {
    producer.close();
  }
}
