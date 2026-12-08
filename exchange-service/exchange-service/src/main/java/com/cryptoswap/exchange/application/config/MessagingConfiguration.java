package com.cryptoswap.exchange.application.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.cloud.stream.binder.kafka.utils.DlqPartitionFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration(proxyBeanMethods = false)
public class MessagingConfiguration {

  @Bean
  DlqPartitionFunction deadLetterPartitionByKey() {
    return (group, record, exception) -> null;
  }

  @Bean
  KafkaAdmin.NewTopics publishedTopics(EventRouting routing) {
    return new KafkaAdmin.NewTopics(routing.outbound().values().stream()
      .map(route -> TopicBuilder.name(route.destination()).build())
      .toArray(NewTopic[]::new));
  }
}
