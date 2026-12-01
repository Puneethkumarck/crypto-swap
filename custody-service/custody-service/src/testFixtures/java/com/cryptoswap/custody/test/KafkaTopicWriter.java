package com.cryptoswap.custody.test;

import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;

// Plays exchange-service on the broker: publishes a request as JSON, keyed as it would key it.
public final class KafkaTopicWriter {

  private final String bootstrapServers;
  private final ObjectMapper objectMapper;

  public KafkaTopicWriter(String bootstrapServers, ObjectMapper objectMapper) {
    this.bootstrapServers = bootstrapServers;
    this.objectMapper = objectMapper;
  }

  public void send(String topic, String key, Object payload) {
    sendRaw(topic, key, objectMapper.writeValueAsString(payload));
  }

  public void sendRaw(String topic, String key, String body) {
    sendRaw(topic, null, key, body);
  }

  // A record on the given partition, or on the one its key selects when none is given.
  public void sendRaw(String topic, @Nullable Integer partition, String key, String body) {
    try (var producer = new KafkaProducer<String, String>(Map.of(
      ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
      ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
      ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
      producer.send(new ProducerRecord<>(topic, partition, key, body)).get(10, TimeUnit.SECONDS);
    } catch (ExecutionException | TimeoutException e) {
      throw new IllegalStateException("Could not send to " + topic, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted sending to " + topic, e);
    }
  }
}
