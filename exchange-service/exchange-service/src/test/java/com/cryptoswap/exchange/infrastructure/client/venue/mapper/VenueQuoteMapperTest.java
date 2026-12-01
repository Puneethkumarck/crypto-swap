package com.cryptoswap.exchange.infrastructure.client.venue.mapper;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.ETH_USDT_QUOTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class VenueQuoteMapperTest {

  private final VenueQuoteMapper mapper = Mappers.getMapper(VenueQuoteMapper.class);

  @Test
  void shouldMapTheQuoteToTheVenuesTerms() {
    // when
    var actual = mapper.toDomain(BTC_ETH, BTC_ETH_QUOTE);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_TERMS);
  }

  @Test
  void shouldNameTheAssetsAsVenueServiceDoes() {
    // then
    assertThat(mapper.toRequest(Asset.USDT)).isEqualTo(com.cryptoswap.venue.api.model.Asset.USDT);
    assertThat(mapper.toDomain(com.cryptoswap.venue.api.model.Asset.BTC)).isEqualTo(Asset.BTC);
  }

  @Test
  void shouldRefuseAQuoteForAnotherPair() {
    // when / then
    assertThatThrownBy(() -> mapper.toDomain(BTC_ETH, ETH_USDT_QUOTE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("venue-service quoted ETH to USDT for BTC to ETH");
  }

  @Test
  void shouldRefuseAPriceThatIsNotANumber() {
    // given
    var quote = new VenueQuoteResponse(BTC_ETH_QUOTE.send(), BTC_ETH_QUOTE.receive(), "twenty",
      BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), BTC_ETH_QUOTE.venueFeeRate(), BTC_ETH_QUOTE.networkFee());

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(BTC_ETH, quote)).isInstanceOf(NumberFormatException.class);
  }

  @Test
  void shouldRefuseAnAmountFinerThanItsAsset() {
    // when / then
    assertThatThrownBy(() -> mapper.toDomain(new CryptoAmountResponse("0.000000001",
      com.cryptoswap.venue.api.model.Asset.BTC)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("BTC has 8 decimals, got 0.000000001");
  }
}
