package com.cryptoswap.custody.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

// The requestTransferDeadLetters binding: the transfer requests' dead-letter topic.
@Component("requestTransferDeadLetters")
class RequestTransferDeadLetterConsumer extends DeadLetterConsumer {

  RequestTransferDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
