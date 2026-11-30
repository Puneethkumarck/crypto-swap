package com.cryptoswap.venue.application.controller.quote;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.VenueQuote;
import java.util.Arrays;
import org.springframework.stereotype.Component;

@Component
class VenueQuoteMapper {

  Asset toAsset(String name) {
    return Arrays.stream(Asset.values())
      .filter(asset -> asset.name().equals(name))
      .findFirst()
      .orElseThrow(() -> new UnknownAssetException(name));
  }

  VenueQuoteResponse toResponse(VenueQuote quote) {
    return new VenueQuoteResponse(toApi(quote.pair().send()), toApi(quote.pair().receive()),
      quote.price().toPlainString(), toResponse(quote.minimum()), toResponse(quote.maximum()),
      quote.venueFeeRate().toPlainString(), toResponse(quote.networkFee()));
  }

  private static CryptoAmountResponse toResponse(CryptoAmount amount) {
    return new CryptoAmountResponse(amount.value().toPlainString(), toApi(amount.asset()));
  }

  private static com.cryptoswap.venue.api.model.Asset toApi(Asset asset) {
    return com.cryptoswap.venue.api.model.Asset.valueOf(asset.name());
  }
}
