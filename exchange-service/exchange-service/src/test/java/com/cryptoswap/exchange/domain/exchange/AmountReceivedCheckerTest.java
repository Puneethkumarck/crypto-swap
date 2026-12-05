package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// The fixtures' screened Exchange received 0.5 BTC.
@ExtendWith(MockitoExtension.class)
class AmountReceivedCheckerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private Estimator estimator;

  @InjectMocks
  private AmountReceivedChecker checker;

  @ParameterizedTest
  @CsvSource({"0.1, 1, WITHIN_LIMITS", "0.5, 1, WITHIN_LIMITS", "0.1, 0.5, WITHIN_LIMITS",
    "0.50000001, 1, OUTSIDE_LIMITS", "0.1, 0.49999999, OUTSIDE_LIMITS"})
  void shouldCheckTheAmountReceivedAgainstThePairsFreshLimitsBothIncluded(String minimum, String maximum,
    AmountCheck expected) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.limits(BTC_ETH)).willReturn(new Limits(cryptoAmount(minimum, Asset.BTC),
      cryptoAmount(maximum, Asset.BTC)));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAnswerWithinWithoutAReadOnceTheSweepWasRequested() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepRefusedExchange()));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheck.WITHIN_LIMITS);
    then(estimator).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerOutsideWithoutAReadOnceARefundIsDue() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheck.OUTSIDE_LIMITS);
    then(estimator).shouldHaveNoInteractions();
  }

  @Test
  void shouldPassOnAFailedRead() {
    // given
    var unavailable = VenueUnavailableException.reported(new IllegalStateException("Venue down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.limits(BTC_ETH)).willThrow(unavailable);

    // when / then
    assertThatThrownBy(() -> checker.check(SOME_EXCHANGE_ID)).isSameAs(unavailable);
  }
}
