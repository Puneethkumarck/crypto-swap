package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.CREATE_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CreateExchangeTest {

  @Test
  void shouldGiveTheSameHashForTheSameRequest() {
    // given
    var same = createExchangeBuilder().build();

    // when
    var actual = same.payloadHash();

    // then
    assertThat(actual).isEqualTo(CREATE_EXCHANGE.payloadHash());
  }

  @Test
  void shouldCompareTheAmountByValue() {
    // given
    var written = createExchangeBuilder()
      .entered(new EnteredAmount(Side.SEND, new CryptoAmount(new BigDecimal("0.50000"), Asset.BTC)))
      .build();

    // when
    var actual = written.payloadHash();

    // then
    assertThat(actual).isEqualTo(CREATE_EXCHANGE.payloadHash());
  }

  @Test
  void shouldNotHashTheIdempotencyKey() {
    // given
    var otherKey = createExchangeBuilder()
      .idempotencyKey(new IdempotencyKey(UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110"))).build();

    // when
    var actual = otherKey.payloadHash();

    // then
    assertThat(actual).isEqualTo(CREATE_EXCHANGE.payloadHash());
  }

  @ParameterizedTest
  @MethodSource("otherRequests")
  void shouldGiveAnotherHashWhenAFieldDiffers(CreateExchange other) {
    // when
    var actual = other.payloadHash();

    // then
    assertThat(actual).isNotEqualTo(CREATE_EXCHANGE.payloadHash());
  }

  @Test
  void shouldTellAnAbsentFieldFromAnEmptyOne() {
    // given
    var absent = createExchangeBuilder().email(null).build();
    var empty = createExchangeBuilder().email("").build();

    // when
    var actual = absent.payloadHash();

    // then
    assertThat(actual).isNotEqualTo(empty.payloadHash());
  }

  @Test
  void shouldNotLetOneFieldRunIntoTheNext() {
    // given
    var first = createExchangeBuilder().refundAddress("ab").email("c").build();
    var second = createExchangeBuilder().refundAddress("a").email("bc").build();

    // when
    var actual = first.payloadHash();

    // then
    assertThat(actual).isNotEqualTo(second.payloadHash());
  }

  static Stream<Arguments> otherRequests() {
    return Stream.of(
      Arguments.of(createExchangeBuilder().pair(new Pair(Asset.BTC, Asset.USDT)).build()),
      Arguments.of(createExchangeBuilder().pair(new Pair(Asset.ETH, Asset.BTC))
        .entered(new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.ETH))).build()),
      Arguments.of(createExchangeBuilder().entered(new EnteredAmount(Side.RECEIVE, cryptoAmount("0.5", Asset.ETH)))
        .build()),
      Arguments.of(createExchangeBuilder().entered(new EnteredAmount(Side.SEND, cryptoAmount("0.6", Asset.BTC)))
        .build()),
      Arguments.of(createExchangeBuilder().recipientAddress("0x0000000000000000000000000000000000000001").build()),
      Arguments.of(createExchangeBuilder().refundAddress(null).build()),
      Arguments.of(createExchangeBuilder().email("other@example.com").build()),
      Arguments.of(createExchangeBuilder().actionSecretHash(ActionSecretHash.of("another-secret")).build()));
  }
}
