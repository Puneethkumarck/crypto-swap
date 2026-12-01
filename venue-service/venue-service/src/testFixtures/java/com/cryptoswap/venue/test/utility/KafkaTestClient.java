package com.cryptoswap.venue.test.utility;

import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

// Plays another service on the broker: publishes a record as JSON, as exchange-service would, and
// reads a topic from its start, as a consumer of venue-service's events would.
public class KafkaTestClient {

  private final String bootstrapServers;
  private final ObjectMapper objectMapper;

  public KafkaTestClient(String bootstrapServers, ObjectMapper objectMapper) {
    this.bootstrapServers = bootstrapServers;
    this.objectMapper = objectMapper;
  }

  public void send(String topic, String key, Object payload) {
    sendRaw(topic, key, objectMapper.writeValueAsString(payload));
  }

  public void sendRaw(String topic, String key, String body) {
    send(new ProducerRecord<>(topic, key, body));
  }

  // To the partition given, whatever the key would select.
  public void sendRaw(String topic, int partition, String key, String body) {
    send(new ProducerRecord<>(topic, partition, key, body));
  }

  private void send(ProducerRecord<String, String> record) {
    var topic = record.topic();
    try (var producer = new KafkaProducer<String, String>(Map.of(
      ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
      ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
      producer.send(record).get(10, TimeUnit.SECONDS);
    } catch (ExecutionException | TimeoutException e) {
      throw new IllegalStateException("Could not send to " + topic, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted sending to " + topic, e);
    }
  }

  // The records on the topic, read from its start for the whole wait: what a test expects not to
  // arrive has had its chance.
  public List<ConsumerRecord<String, String>> records(String topic, Duration wait) {
    return records(topic, wait, found -> false);
  }

  // The records on the topic, read from its start until they satisfy the condition or the wait ends.
  public List<ConsumerRecord<String, String>> recordsUntil(String topic, Duration wait,
    Predicate<List<ConsumerRecord<String, String>>> condition) {
    return records(topic, wait, condition);
  }

  private List<ConsumerRecord<String, String>> records(String topic, Duration wait,
    Predicate<List<ConsumerRecord<String, String>>> done) {
    var found = new ArrayList<ConsumerRecord<String, String>>();
    try (var consumer = new KafkaConsumer<String, String>(Map.of(
      ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
      ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
      ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
      ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
      consumer.subscribe(List.of(topic));
      var deadline = System.nanoTime() + wait.toNanos();
      while (System.nanoTime() < deadline && !done.test(found)) {
        consumer.poll(Duration.ofMillis(200)).forEach(found::add);
      }
    }
    return found;
  }

  public <T> T read(ConsumerRecord<String, String> record, Class<T> type) {
    return objectMapper.readValue(record.value(), type);
  }
}
