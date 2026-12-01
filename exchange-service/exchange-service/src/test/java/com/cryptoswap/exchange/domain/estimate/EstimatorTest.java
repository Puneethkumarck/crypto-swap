package com.cryptoswap.exchange.domain.estimate;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EstimatorTest {

  private static final Limits LIMITS = new Limits(cryptoAmount("0.00010061", Asset.BTC),
    cryptoAmount("100", Asset.BTC));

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
    assertThat(actual).isEqualTo(LIMITS);
  }

  @Test
  void shouldEstimateFromTheVenuesTerms() {
    // given
    given(venue.terms(BTC_ETH)).willReturn(BTC_ETH_TERMS);
    var expected = new Estimate(BTC_ETH, Side.SEND, cryptoAmount("0.5", Asset.BTC), cryptoAmount("9.93905", Asset.ETH),
      LIMITS);

    // when
    var actual = estimator.estimate(BTC_ETH, new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC)));

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
