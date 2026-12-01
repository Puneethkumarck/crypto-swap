package com.cryptoswap.venue.domain.quote;

import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.ETH_USDC_MARKET;
import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueQuote;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueQuoteServiceTest {

  @Mock
  private VenueTermsProvider venue;

  @InjectMocks
  private VenueQuoteService service;

  @Test
  void shouldQuoteAPairFromTheVenueMarketAndTheReceiveAssetWithdrawalFee() {
    // given
    var pair = new Pair(Asset.USDC, Asset.ETH);
    given(venue.market(pair)).willReturn(ETH_USDC_MARKET);
    given(venue.withdrawalFee(Asset.ETH)).willReturn(cryptoAmount("0.0012", Asset.ETH));
    var expected = new VenueQuote(pair, new BigDecimal("0.000333333333333333"), cryptoAmount("5", Asset.USDC),
      cryptoAmount("9000000", Asset.USDC), new BigDecimal("0.00075"), cryptoAmount("0.0012", Asset.ETH));

    // when
    var actual = service.quote(pair);

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldPassOnAnUnavailableVenueWithoutAskingForTheFee() {
    // given
    var pair = new Pair(Asset.ETH, Asset.USDC);
    given(venue.market(pair)).willThrow(VenueUnavailableException.unexpectedAnswer("The Venue gave no price"));

    // when / then
    assertThatThrownBy(() -> service.quote(pair))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue gave no price");
    then(venue).should(never()).withdrawalFee(Asset.USDC);
  }
}
