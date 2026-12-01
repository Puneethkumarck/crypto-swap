package com.cryptoswap.compliance.test;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;

// Plays exchange-service on the broker: sends a record with a string key and body, and waits for the broker to
// take it.
public final class KafkaTestProducer implements AutoCloseable {

  private final KafkaProducer<String, String> producer;

  public KafkaTestProducer(String bootstrapServers) {
    this.producer = new KafkaProducer<>(Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers),
      new StringSerializer(), new StringSerializer());
  }

  public RecordMetadata send(String topic, String key, String body) {
    return send(topic, null, key, body);
  }

  // A record on the given partition, or on the one its key selects when none is given.
  public RecordMetadata send(String topic, @Nullable Integer partition, String key, String body) {
    try {
      return producer.send(new ProducerRecord<>(topic, partition, key, body)).get(10, TimeUnit.SECONDS);
    } catch (ExecutionException | TimeoutException e) {
      throw new IllegalStateException("Could not send to " + topic, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted sending to " + topic, e);
    }
  }

  @Override
  public void close() {
    producer.close();
  }
}
