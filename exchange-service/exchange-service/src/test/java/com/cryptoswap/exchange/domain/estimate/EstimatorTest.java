package com.cryptoswap.exchange.domain.estimate;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.FreshQuote;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EstimatorTest {

  @Mock
  private VenueTermsProvider venue;

  private Estimator estimator;

  @BeforeEach
  void setUp() {
    estimator = new Estimator(venue, SOME_MARGIN);
  }

  @Test
  void shouldGiveThePairsLimitsFromTheVenuesTerms() {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);

    // when
    var actual = estimator.limits(BTC_ETH);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS);
  }

  @Test
  void shouldEstimateFromTheVenuesTerms() {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);

    // when
    var actual = estimator.estimate(BTC_ETH, new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC)));

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE);
  }

  @Test
  void shouldGiveTheLimitsAndTheEstimateForAnAmountReceivedWithin() {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);
    var expected = new FreshQuote(BTC_ETH_LIMITS, BTC_ETH_SEND_ESTIMATE);

    // when
    var actual = estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadTheVenuesTermsOnceForTheLimitsAndTheEstimate() {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);

    // when
    estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC));

    // then
    then(venue).should(times(1)).terms(BTC_ETH);
  }

  @ParameterizedTest
  @ValueSource(strings = {"0.0001006", "100.00000001"})
  void shouldGiveNoEstimateForAnAmountReceivedOutsideTheLimits(String received) {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);
    var expected = new FreshQuote(BTC_ETH_LIMITS, null);

    // when
    var actual = estimator.quote(BTC_ETH, cryptoAmount(received, Asset.BTC));

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
