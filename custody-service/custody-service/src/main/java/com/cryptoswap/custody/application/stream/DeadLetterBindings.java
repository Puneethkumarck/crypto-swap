package com.cryptoswap.custody.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// One dead-letter binding per consumed topic, named <binding>DeadLetters (application.yml).
@Configuration(proxyBeanMethods = false)
class DeadLetterBindings {

  @Bean("requestTransferDeadLetters")
  DeadLetterConsumer requestTransferDeadLetters(MeterRegistry meterRegistry) {
    return new DeadLetterConsumer(meterRegistry);
  }

  @Bean("releaseDepositAddressDeadLetters")
  DeadLetterConsumer releaseDepositAddressDeadLetters(MeterRegistry meterRegistry) {
    return new DeadLetterConsumer(meterRegistry);
  }
}
