package com.cryptoswap.venue.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

// The watchDepositDeadLetters binding: the watch commands' dead-letter topic.
@Component("watchDepositDeadLetters")
class WatchDepositDeadLetterConsumer extends DeadLetterConsumer {

  WatchDepositDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
