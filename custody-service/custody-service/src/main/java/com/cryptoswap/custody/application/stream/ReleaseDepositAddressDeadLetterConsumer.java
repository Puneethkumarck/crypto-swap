package com.cryptoswap.custody.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

// The releaseDepositAddressDeadLetters binding: the Deposit Address releases' dead-letter topic.
@Component("releaseDepositAddressDeadLetters")
class ReleaseDepositAddressDeadLetterConsumer extends DeadLetterConsumer {

  ReleaseDepositAddressDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
