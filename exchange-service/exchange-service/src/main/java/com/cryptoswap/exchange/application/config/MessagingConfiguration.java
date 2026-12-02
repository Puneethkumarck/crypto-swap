package com.cryptoswap.exchange.application.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.cloud.stream.binder.kafka.utils.DlqPartitionFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

// Messaging goes through Spring Cloud Stream's Kafka binder (ADR-0014); the bindings are in application.yml.
@Configuration(proxyBeanMethods = false)
public class MessagingConfiguration {

  // The binder writes a dead letter to the partition it was read from unless told otherwise. No partition lets the
  // producer choose by the record's key, so each Exchange's dead letters stay in order and the dead-letter topic
  // needs no particular partition count.
  @Bean
  DlqPartitionFunction deadLetterPartitionByKey() {
    return (group, record, exception) -> null;
  }

  // The binder creates a published topic only on the first send, so every published topic (the Status topic and the
  // request topics of the services exchange-service asks) is created at start-up and a consumer can subscribe before
  // the first record. No partition count is declared: an existing topic is never
  // grown, which would move keys between partitions and break each Exchange's order (ADR-0014).
  @Bean
  KafkaAdmin.NewTopics publishedTopics(EventRouting routing) {
    return new KafkaAdmin.NewTopics(routing.outbound().values().stream()
      .map(route -> TopicBuilder.name(route.destination()).build())
      .toArray(NewTopic[]::new));
  }
}
