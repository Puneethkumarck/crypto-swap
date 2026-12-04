package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class VenueOrderResultTest {

  static Stream<Arguments> brokenResults() {
    return Stream.of(
      Arguments.of("a negative amount sold", completed(btc("-0.1"), btc("0.6"), btc("0"), eth("1"), eth("0")),
        IllegalArgumentException.class, "A Venue Order's sold is never negative, got -0.1 BTC"),
      Arguments.of("a negative fee", completed(btc("0.5"), btc("0"), btc("0"), eth("1"), eth("-0.1")),
        IllegalArgumentException.class, "A Venue Order's venueFee is never negative, got -0.1 ETH"),
      Arguments.of("unfilled in the Asset received", completed(btc("0.5"), eth("0"), btc("0"), eth("1"), eth("0")),
        IllegalArgumentException.class, "A Venue Order's unfilled is in BTC, got 0 ETH"),
      Arguments.of("a fee in the Asset sent", completed(btc("0.5"), btc("0"), btc("0"), eth("1"), btc("0")),
        IllegalArgumentException.class, "A Venue Order's venueFee is in ETH, got 0 BTC"),
      Arguments.of("more tradable than unfilled", completed(btc("0.3"), btc("0.2"), btc("0.21"), eth("1"), eth("0")),
        IllegalArgumentException.class, "A Venue Order cannot have more tradable (0.21 BTC) than unfilled (0.2 BTC)"),
      Arguments.of("no tradable remainder", completed(btc("0.5"), btc("0"), null, eth("1"), eth("0")),
        NullPointerException.class, "tradableRemainder"),
      Arguments.of("no Venue reference", (Supplier<VenueOrderResult>) () -> new VenueOrderResult(
        VenueOrderOutcome.COMPLETED, null, btc("0.5"), btc("0"), btc("0"), eth("1"), eth("0"), null),
        NullPointerException.class, "venueOrderReference"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("brokenResults")
  void shouldRefuseACompletedResultThatBreaksTheContract(String name, Supplier<VenueOrderResult> result,
    Class<? extends Exception> type, String message) {
    // when / then
    assertThatThrownBy(result::get).isInstanceOf(type).hasMessage(message);
  }

  private static Supplier<VenueOrderResult> completed(CryptoAmount sold, CryptoAmount unfilled,
    @org.jspecify.annotations.Nullable CryptoAmount tradable, CryptoAmount proceeds, CryptoAmount fee) {
    return () -> new VenueOrderResult(VenueOrderOutcome.COMPLETED, SOME_BINANCE_ORDER_ID, sold, unfilled, tradable,
      proceeds, fee, null);
  }
}
