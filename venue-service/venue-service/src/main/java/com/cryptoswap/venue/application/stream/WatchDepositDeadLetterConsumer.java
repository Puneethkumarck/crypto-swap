package com.cryptoswap.venue.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component("watchDepositDeadLetters")
class WatchDepositDeadLetterConsumer extends DeadLetterConsumer {

  WatchDepositDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
