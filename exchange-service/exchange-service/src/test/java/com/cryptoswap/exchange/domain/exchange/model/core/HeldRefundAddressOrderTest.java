package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class HeldRefundAddressOrderTest {

  @Test
  void shouldKeepWhatTheOperatorDecided() {
    // when
    var actual = new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.RELEASE,
      SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON);

    // then
    assertThat(actual).isEqualTo(SOME_HELD_ADDRESS_RELEASE);
  }

  @ParameterizedTest
  @MethodSource("ordersMissingAField")
  void shouldRefuseAMissingField(Supplier<HeldRefundAddressOrder> order, String field) {
    // when / then
    assertThatThrownBy(order::get).isInstanceOf(NullPointerException.class).hasMessage(field);
  }

  static Stream<Arguments> ordersMissingAField() {
    return Stream.of(
      Arguments.of((Supplier<HeldRefundAddressOrder>) () -> new HeldRefundAddressOrder(null,
        HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON), "idempotencyKey"),
      Arguments.of((Supplier<HeldRefundAddressOrder>) () -> new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, null,
        SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON), "outcome"),
      Arguments.of((Supplier<HeldRefundAddressOrder>) () -> new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY,
        HeldRefundAddressOutcome.RELEASE, null, SOME_HELD_ADDRESS_REASON), "refundAddress"),
      Arguments.of((Supplier<HeldRefundAddressOrder>) () -> new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY,
        HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS, null), "reason"));
  }
}
