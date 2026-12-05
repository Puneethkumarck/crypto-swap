package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PayoutResultTest {

  static Stream<Arguments> brokenResults() {
    return Stream.of(
      Arguments.of("an amount of zero",
        (Supplier<PayoutResult>) () -> PayoutResult.failed(eth("0"), null, "refused"),
        IllegalArgumentException.class, "A payout has a positive amount, got 0 ETH"),
      Arguments.of("a completed payout with no hash",
        (Supplier<PayoutResult>) () -> new PayoutResult(PayoutOutcome.COMPLETED, eth("1"),
          SOME_BINANCE_WITHDRAWAL_ID, " ", SOME_PAYOUT_FEE, null),
        IllegalArgumentException.class, "A completed payout has a transaction hash"),
      Arguments.of("a completed payout with no fee",
        (Supplier<PayoutResult>) () -> new PayoutResult(PayoutOutcome.COMPLETED, eth("1"),
          SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, null, null),
        NullPointerException.class, "fee"),
      Arguments.of("a fee in another Asset",
        (Supplier<PayoutResult>) () -> PayoutResult.completed(eth("1"), SOME_BINANCE_WITHDRAWAL_ID,
          SOME_PAYOUT_HASH, btc("0.0001")),
        IllegalArgumentException.class, "A payout's fee is in its Asset ETH, got 0.0001 BTC"),
      Arguments.of("a negative fee",
        (Supplier<PayoutResult>) () -> PayoutResult.completed(eth("1"), SOME_BINANCE_WITHDRAWAL_ID,
          SOME_PAYOUT_HASH, eth("-0.1")),
        IllegalArgumentException.class, "A payout's fee is at least 0 and below 1 ETH, got -0.1 ETH"),
      Arguments.of("a fee of the whole amount",
        (Supplier<PayoutResult>) () -> PayoutResult.completed(eth("1"), SOME_BINANCE_WITHDRAWAL_ID,
          SOME_PAYOUT_HASH, eth("1")),
        IllegalArgumentException.class, "A payout's fee is at least 0 and below 1 ETH, got 1 ETH"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("brokenResults")
  void shouldRefuseAResultThatBreaksTheContract(String name, Supplier<PayoutResult> result,
    Class<? extends Exception> type, String message) {
    // when / then
    assertThatThrownBy(result::get).isInstanceOf(type).hasMessage(message);
  }

  @Test
  void shouldKeepACompletedResult() {
    // when
    var actual = PayoutResult.completed(eth("8.07470021"), SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH,
      SOME_PAYOUT_FEE);

    // then
    assertThat(actual).isEqualTo(COMPLETED_PAYOUT);
  }

  @Test
  void shouldKeepAFailedResultWithNoFee() {
    // when
    var actual = PayoutResult.failed(eth("1"), null, "refused");

    // then
    assertThat(actual).isEqualTo(new PayoutResult(PayoutOutcome.FAILED, eth("1"), null, null, null, "refused"));
  }
}
