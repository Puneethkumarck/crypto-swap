package com.cryptoswap.custody.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component("releaseDepositAddressDeadLetters")
class ReleaseDepositAddressDeadLetterConsumer extends DeadLetterConsumer {

  ReleaseDepositAddressDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
