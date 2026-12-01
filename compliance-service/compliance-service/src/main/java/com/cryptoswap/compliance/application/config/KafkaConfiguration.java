package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.application.stream.DeadLetterAlertingRecoverer;
import com.cryptoswap.compliance.application.stream.NonRetryableMessageException;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.json.JsonMapper;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJacksonJsonMessageConverter;
import org.springframework.util.backoff.FixedBackOff;

// Messages travel as JSON strings keyed by the Exchange ID, through Spring Kafka (ADR-0014). Spring Boot hands the
// converter and the error handler to every listener container.
@Configuration(proxyBeanMethods = false)
public class KafkaConfiguration {

  // Three attempts in all, a second apart, then the dead-letter topic (ADR-0014).
  static final long RETRY_INTERVAL_MILLIS = 1000;
  static final long RETRIES = 2;

  // Reads a record's JSON into the listener's contract type; no type header is written or read.
  @Bean
  RecordMessageConverter recordMessageConverter(JsonMapper jsonMapper) {
    return new StringJacksonJsonMessageConverter(jsonMapper);
  }

  // A record that fails for good goes to <topic>-dlt with the failure in its headers, partitioned by its key, so
  // the dead-letter topic needs no particular partition count. A NonRetryableMessageException, and a record that
  // cannot be read, go there without a retry.
  @Bean
  CommonErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafkaOperations, MeterRegistry meterRegistry,
    EventRouting routing) {
    var recoverer = new DeadLetterAlertingRecoverer(new DeadLetterPublishingRecoverer(kafkaOperations,
      (record, exception) -> new TopicPartition(record.topic() + EventRouting.DEAD_LETTER_SUFFIX, -1)),
      meterRegistry, routing.inbound().values());
    var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(RETRY_INTERVAL_MILLIS, RETRIES));
    handler.addNotRetryableExceptions(NonRetryableMessageException.class);
    return handler;
  }

  // The topics this service owns: its request topic, that topic's dead-letter topic, and its result topic. They are
  // created with the broker's default partition count when missing; no partition count is declared, so an existing
  // topic is never grown, which would move keys between partitions and break each Exchange's order (ADR-0014).
  @Bean
  KafkaAdmin.NewTopics complianceTopics(EventRouting routing) {
    var requests = routing.inbound().values().stream()
      .flatMap(topic -> Stream.of(topic, topic + EventRouting.DEAD_LETTER_SUFFIX));
    var results = routing.outbound().values().stream().map(EventRouting.Route::destination);
    return new KafkaAdmin.NewTopics(Stream.concat(requests, results)
      .map(topic -> TopicBuilder.name(topic).build())
      .toArray(NewTopic[]::new));
  }
}
