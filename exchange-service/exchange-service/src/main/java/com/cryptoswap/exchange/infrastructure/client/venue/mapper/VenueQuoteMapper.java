package com.cryptoswap.exchange.infrastructure.client.venue.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import java.math.BigDecimal;
import org.mapstruct.Mapper;

// Between venue-service's quote contract and the domain's terms. Any field the domain cannot accept
// (an Asset other than asked, a number that does not parse, an amount finer than its Asset) throws
// IllegalArgumentException: the quote is not usable.
@Mapper
public interface VenueQuoteMapper {

  com.cryptoswap.venue.api.model.Asset toContract(Asset asset);

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  default VenueTerms toTerms(Pair pair, VenueQuoteResponse quote) {
    if (toDomain(quote.send()) != pair.send() || toDomain(quote.receive()) != pair.receive()) {
      throw new IllegalArgumentException("venue-service quoted %s to %s for %s".formatted(quote.send(),
        quote.receive(), pair));
    }
    return new VenueTerms(pair, new BigDecimal(quote.price()), toDomain(quote.minimum()), toDomain(quote.maximum()),
      new BigDecimal(quote.venueFeeRate()), toDomain(quote.networkFee()));
  }

  default CryptoAmount toDomain(CryptoAmountResponse amount) {
    return new CryptoAmount(new BigDecimal(amount.value()), toDomain(amount.asset()));
  }
}
