package com.cryptoswap.venue.domain.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class VenueQuoteServiceTest {

  private static final VenueMarket ETH_USDC = new VenueMarket(Asset.ETH, Asset.USDC, true, new BigDecimal("3000"),
    new BigDecimal("0.0001"), new BigDecimal("9000"), new BigDecimal("5"), new BigDecimal("9000000"),
    new BigDecimal("0.00075"));

  private static final class FakeVenue implements Venue {

    private final List<String> calls = new ArrayList<>();
    private final boolean available;

    private FakeVenue(boolean available) {
      this.available = available;
    }

    @Override
    public VenueMarket market(Pair pair) {
      calls.add("market " + pair.send() + "/" + pair.receive());
      if (!available) {
        throw new VenueUnavailableException("The Venue did not answer");
      }
      return ETH_USDC;
    }

    @Override
    public BigDecimal withdrawalFee(Asset asset) {
      calls.add("withdrawal fee " + asset);
      return new BigDecimal("0.0012");
    }
  }

  @Test
  void shouldQuoteAPairFromTheVenueMarketAndTheReceiveAssetWithdrawalFee() {
    // given
    var venue = new FakeVenue(true);
    var service = new VenueQuoteService(venue);
    var pair = new Pair(Asset.USDC, Asset.ETH);
    var expected = VenueQuote.from(pair, ETH_USDC, new BigDecimal("0.0012"));

    // when
    var actual = service.quote(pair);

    // then
    assertThat(actual).isEqualTo(expected);
    assertThat(actual.networkFee()).isEqualTo(new CryptoAmount(new BigDecimal("0.0012"), Asset.ETH));
    assertThat(venue.calls).containsExactly("market USDC/ETH", "withdrawal fee ETH");
  }

  @Test
  void shouldPassOnAnUnavailableVenue() {
    // given
    var venue = new FakeVenue(false);
    var service = new VenueQuoteService(venue);

    // when / then
    assertThatThrownBy(() -> service.quote(new Pair(Asset.ETH, Asset.USDC)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue did not answer");
  }
}
