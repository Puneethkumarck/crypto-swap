package com.cryptoswap.custody.application.config;

import org.springframework.cloud.stream.binder.kafka.utils.DlqPartitionFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class MessagingConfiguration {

  @Bean
  DlqPartitionFunction deadLetterPartitionByKey() {
    return (group, record, exception) -> null;
  }
}
