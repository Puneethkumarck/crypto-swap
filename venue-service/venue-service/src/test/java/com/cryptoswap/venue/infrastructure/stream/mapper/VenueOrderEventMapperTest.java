package com.cryptoswap.venue.infrastructure.stream.mapper;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SETTLED_AT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_REJECTION;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.aPlaceVenueOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueOrderOutcome;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class VenueOrderEventMapperTest {

  private final VenueOrderEventMapper mapper = Mappers.getMapper(VenueOrderEventMapper.class);

  @Test
  void shouldMapAFailedOrderWithItsReasonAndNoFill() {
    // given
    var order = newOrder();
    var event = (VenueOrderSettled) order.fail(SOME_REJECTION, SETTLE_CLOCK).event();

    // when
    var contract = mapper.toEvent(event);

    // then
    assertThat(contract).isEqualTo(new VenueOrderSettledEvent(order.publicId(), order.exchangeId(),
      order.idempotencyReference(), Asset.ETH, Asset.USDT, new CryptoAmountResponse("0.5", Asset.ETH),
      VenueOrderOutcome.FAILED, null, null, null, null, null, null, SOME_REJECTION, SETTLED_AT));
  }

  @Test
  void shouldWriteAmountsAndThePriceWithoutAnExponent() {
    // given
    var order = newOrder(aPlaceVenueOrder()
      .amount(new CryptoAmount(new BigDecimal("1000"), com.cryptoswap.venue.domain.common.model.Asset.USDT))
      .receiveAsset(com.cryptoswap.venue.domain.common.model.Asset.BTC).build());
    var fill = new VenueFill("1", new BigDecimal("1000"), new BigDecimal("0.02"), new BigDecimal("0.00002"),
      BigDecimal.ZERO);
    var event = (VenueOrderSettled) order.complete(fill, SETTLE_CLOCK).event();

    // when
    var contract = mapper.toEvent(event);

    // then
    assertThat(contract).usingRecursiveComparison()
      .isEqualTo(new VenueOrderSettledEvent(order.publicId(), order.exchangeId(), order.idempotencyReference(),
        Asset.USDT, Asset.BTC, new CryptoAmountResponse("1000", Asset.USDT), VenueOrderOutcome.COMPLETED, "1",
        new CryptoAmountResponse("1000", Asset.USDT), new CryptoAmountResponse("0", Asset.USDT),
        new CryptoAmountResponse("0.02", Asset.BTC), new CryptoAmountResponse("0.00002", Asset.BTC), "0.00002", null,
        SETTLED_AT, new CryptoAmountResponse("0", Asset.USDT)));
  }
}
