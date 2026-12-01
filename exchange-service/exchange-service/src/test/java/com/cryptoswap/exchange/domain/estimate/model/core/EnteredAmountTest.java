package com.cryptoswap.exchange.domain.estimate.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import com.cryptoswap.exchange.test.fixtures.InvalidAmountProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class EnteredAmountTest {

  private static final Pair ETH_USDT = new Pair(Asset.ETH, Asset.USDT);

  @Test
  void shouldTakeASendAmountInTheSendAsset() {
    // given
    var expected = new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = EnteredAmount.parse("0.5", Side.SEND, BTC_ETH);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTakeAReceiveAmountInTheReceiveAsset() {
    // given
    var expected = new EnteredAmount(Side.RECEIVE, cryptoAmount("10", Asset.ETH));

    // when
    var actual = EnteredAmount.parse("10", Side.RECEIVE, BTC_ETH);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldIgnoreTrailingZerosPastTheDecimals() {
    // given
    var expected = new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = EnteredAmount.parse("0.5000000000", Side.SEND, BTC_ETH);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAcceptAsManyDecimalsAsTheAsset() {
    // when
    var actual = EnteredAmount.parse("0.12345678", Side.SEND, BTC_ETH);

    // then
    assertThat(actual).isEqualTo(new EnteredAmount(Side.SEND, cryptoAmount("0.12345678", Asset.BTC)));
  }

  @Test
  void shouldRefuseMoreDecimalsThanTheSendAsset() {
    // when / then
    assertThatThrownBy(() -> EnteredAmount.parse("0.123456789", Side.SEND, BTC_ETH))
      .isInstanceOf(TooManyDecimalsException.class)
      .hasMessage("BTC allows at most 8 decimal places");
  }

  @Test
  void shouldRefuseMoreDecimalsThanTheReceiveAsset() {
    // when / then
    assertThatThrownBy(() -> EnteredAmount.parse("1.0000001", Side.RECEIVE, ETH_USDT))
      .isInstanceOf(TooManyDecimalsException.class)
      .hasMessage("USDT allows at most 6 decimal places");
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidAmountProvider.class)
  void shouldRefuseWhatIsNotAPositivePlainDecimal(String text) {
    // when / then
    assertThatThrownBy(() -> EnteredAmount.parse(text, Side.SEND, BTC_ETH))
      .isInstanceOf(InvalidAmountException.class)
      .hasMessage("The amount must be a positive decimal number such as 0.5");
  }
}
