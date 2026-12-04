package com.cryptoswap.venue.api.model;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.filledVenueOrderSettledEventBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VenueOrderSettledEventTest {

  @Test
  void shouldGiveNoTradableRemainderThroughTheConstructorBeforeIt() {
    // given
    var full = filledVenueOrderSettledEventBuilder().build();
    var expected = filledVenueOrderSettledEventBuilder().tradableRemainder(null).build();

    // when
    var event = new VenueOrderSettledEvent(full.venueOrderId(), full.exchangeId(), full.idempotencyReference(),
      full.sendAsset(), full.receiveAsset(), full.amount(), full.outcome(), full.venueOrderReference(), full.sold(),
      full.unfilled(), full.proceeds(), full.venueFee(), full.price(), full.failureReason(), full.settledAt());

    // then
    assertThat(event).usingRecursiveComparison().isEqualTo(expected);
  }
}
