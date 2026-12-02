package com.cryptoswap.venue.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

// The withdrawDeadLetters binding: the withdrawal requests' dead-letter topic.
@Component("withdrawDeadLetters")
class WithdrawDeadLetterConsumer extends DeadLetterConsumer {

  WithdrawDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
