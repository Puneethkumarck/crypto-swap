package com.cryptoswap.venue.application.stream;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component("placeVenueOrderDeadLetters")
class PlaceVenueOrderDeadLetterConsumer extends DeadLetterConsumer {

  PlaceVenueOrderDeadLetterConsumer(MeterRegistry meterRegistry) {
    super(meterRegistry);
  }
}
