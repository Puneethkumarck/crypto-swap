package com.cryptoswap.venue.application.controller.quote.mapper;

import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueQuote;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class VenueQuoteMapperTest {

  private final VenueQuoteMapper mapper = Mappers.getMapper(VenueQuoteMapper.class);

  @Test
  void shouldWriteEveryFieldWithDecimalsInPlainNotation() {
    // given
    var quote = new VenueQuote(new Pair(Asset.BTC, Asset.ETH), new BigDecimal("16.666666666666666666"),
      cryptoAmount("0.0001", Asset.BTC), cryptoAmount("6000", Asset.BTC), new BigDecimal("1E-3"),
      cryptoAmount("0.0008", Asset.ETH));
    var expected = new VenueQuoteResponse(com.cryptoswap.venue.api.model.Asset.BTC,
      com.cryptoswap.venue.api.model.Asset.ETH, "16.666666666666666666",
      new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
      new CryptoAmountResponse("6000", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
      new CryptoAmountResponse("0.0008", com.cryptoswap.venue.api.model.Asset.ETH));

    // when
    var actual = mapper.toResponse(quote);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @EnumSource(com.cryptoswap.venue.api.model.Asset.class)
  void shouldMapEachContractAssetToTheDomainAssetOfTheSameName(com.cryptoswap.venue.api.model.Asset asset) {
    // when
    var actual = mapper.toDomain(asset);

    // then
    assertThat(actual).isEqualTo(Asset.valueOf(asset.name()));
  }
}
