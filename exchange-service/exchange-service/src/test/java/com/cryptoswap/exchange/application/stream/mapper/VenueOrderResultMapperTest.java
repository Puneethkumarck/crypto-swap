package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.failedOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class VenueOrderResultMapperTest {

  private final VenueOrderResultMapper mapper = Mappers.getMapper(VenueOrderResultMapper.class);

  @Test
  void shouldMapACompletedResultToTheDomain() {
    // when
    var actual = mapper.toDomain(partFilledOrderResult(SOME_EXCHANGE_ID).build());

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new VenueOrderSettled(SOME_EXCHANGE_ID,
      FIRST_ORDER_REFERENCE, PART_FILLED_ORDER));
  }

  @Test
  void shouldMapAFailedResultToItsReasonAlone() {
    // given
    var result = failedOrderResult(SOME_EXCHANGE_ID, 1).build();

    // when
    var actual = mapper.toDomain(result);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new VenueOrderSettled(SOME_EXCHANGE_ID,
      FIRST_ORDER_REFERENCE, FAILED_ORDER));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("missingParts")
  void shouldRefuseAResultWithAPartMissing(String missing, VenueOrderSettledEvent result, String message) {
    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage(message);
  }

  static Stream<Arguments> missingParts() {
    return Stream.of(
      Arguments.of("exchangeId", partFilledOrderResult(SOME_EXCHANGE_ID).exchangeId(null).build(),
        "A Venue Order result has no Exchange ID"),
      Arguments.of("reference", partFilledOrderResult(SOME_EXCHANGE_ID).idempotencyReference(null).build(),
        "A Venue Order result has no reference"),
      Arguments.of("outcome", partFilledOrderResult(SOME_EXCHANGE_ID).outcome(null).build(),
        "A Venue Order result has no outcome"),
      Arguments.of("venueOrderReference", partFilledOrderResult(SOME_EXCHANGE_ID).venueOrderReference(null).build(),
        "A completed Venue Order result has no Venue reference"),
      Arguments.of("tradableRemainder", partFilledOrderResult(SOME_EXCHANGE_ID).tradableRemainder(null).build(),
        "A completed Venue Order result has no tradableRemainder"),
      Arguments.of("proceeds", partFilledOrderResult(SOME_EXCHANGE_ID).proceeds(null).build(),
        "A completed Venue Order result has no proceeds"),
      Arguments.of("sold", partFilledOrderResult(SOME_EXCHANGE_ID).sold(null).build(),
        "A completed Venue Order result has no sold"),
      Arguments.of("unfilled", partFilledOrderResult(SOME_EXCHANGE_ID).unfilled(null).build(),
        "A completed Venue Order result has no unfilled"),
      Arguments.of("venueFee", partFilledOrderResult(SOME_EXCHANGE_ID).venueFee(null).build(),
        "A completed Venue Order result has no venueFee"));
  }

  @Test
  void shouldRefuseAFigureInTheWrongAsset() {
    // given
    var result = partFilledOrderResult(SOME_EXCHANGE_ID).venueFee(amountOf("0.0048", Asset.BTC)).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order result's venueFee is in BTC, not ETH");
  }

  @Test
  void shouldRefuseMoreTradableThanUnfilled() {
    // given
    var result = partFilledOrderResult(SOME_EXCHANGE_ID).tradableRemainder(amountOf("0.21", Asset.BTC)).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order cannot have more tradable (0.21 BTC) than unfilled (0.2 BTC)");
  }

}
