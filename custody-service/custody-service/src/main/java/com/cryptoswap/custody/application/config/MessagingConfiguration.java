package com.cryptoswap.custody.application.config;

import org.springframework.cloud.stream.binder.kafka.utils.DlqPartitionFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
}
