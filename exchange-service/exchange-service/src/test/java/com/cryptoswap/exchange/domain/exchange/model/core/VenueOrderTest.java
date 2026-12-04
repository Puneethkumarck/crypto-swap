package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_ORDER_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.UNFILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class VenueOrderTest {

  private static final VenueOrder REQUESTED = VenueOrder.requested(1, FIRST_ORDER_REFERENCE, btc("0.5"), Asset.ETH);

  @Test
  void shouldRecordACompletedOrdersFigures() {
    // given
    var expected = new VenueOrder(1, FIRST_ORDER_REFERENCE, btc("0.5"), Asset.ETH, VenueOrderState.COMPLETED,
      SOME_BINANCE_ORDER_ID, btc("0.3"), btc("0.2"), btc("0.19"), eth("4.8"), eth("0.0048"), null);

    // when
    var actual = REQUESTED.settled(PART_FILLED_ORDER);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordAFailedOrdersReason() {
    // given
    var expected = new VenueOrder(1, FIRST_ORDER_REFERENCE, btc("0.5"), Asset.ETH, VenueOrderState.FAILED, null, null,
      null, null, null, null, SOME_ORDER_FAILURE);

    // when
    var actual = REQUESTED.settled(FAILED_ORDER);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAResultInOtherAssets() {
    // given
    var result = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, eth("0.5"), eth("0"), eth("0"), btc("0.03"),
      btc("0"));

    // when / then
    assertThatThrownBy(() -> REQUESTED.settled(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Venue Order %s reports ETH for BTC, not BTC for ETH".formatted(FIRST_ORDER_REFERENCE));
  }

  @Test
  void shouldKeepAsLeftoverWhatWasUnfilledAndCannotSell() {
    // when
    var actual = REQUESTED.settled(PART_FILLED_ORDER).leftover();

    // then
    assertThat(actual).isEqualTo(btc("0.01"));
  }

  static Stream<Arguments> steps() {
    return Stream.of(
      Arguments.of("filled in full", FILLED_ORDER, ConversionStep.POST_THEN_END),
      Arguments.of("filled in part", PART_FILLED_ORDER, ConversionStep.POST_THEN_REPRICE),
      Arguments.of("filled in part with nothing left to sell", VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
        btc("0.3"), btc("0.2"), btc("0"), eth("4.8"), eth("0.0048")), ConversionStep.POST_THEN_END),
      Arguments.of("not filled", UNFILLED_ORDER, ConversionStep.REPRICE),
      Arguments.of("not filled and nothing can sell", VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0"),
        btc("0.5"), btc("0"), eth("0"), eth("0")), ConversionStep.POST_THEN_END),
      Arguments.of("failed", FAILED_ORDER, ConversionStep.STOP));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("steps")
  void shouldSayWhatFollowsASettledOrder(String name, VenueOrderResult result, ConversionStep expected) {
    // when
    var actual = REQUESTED.settled(result).step();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseToSayWhatFollowsAnOrderNotSettled() {
    // when / then
    assertThatThrownBy(REQUESTED::step)
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Venue Order %s has not settled".formatted(FIRST_ORDER_REFERENCE));
  }

  @Test
  void shouldRefuseAnOrderNumberedFromZero() {
    // when / then
    assertThatThrownBy(() -> VenueOrder.requested(0, FIRST_ORDER_REFERENCE, btc("0.5"), Asset.ETH))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order's number is counted from 1, got 0");
  }

  @Test
  void shouldRefuseAnOrderOfNothing() {
    // when / then
    assertThatThrownBy(() -> VenueOrder.requested(1, FIRST_ORDER_REFERENCE, btc("0"), Asset.ETH))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order has a positive amount, got 0 BTC");
  }
}
