package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.Side;
import java.util.List;

// exchange-service's guest routes (ADR-0012), which take no credential. A call that needs the Venue
// throws VenueUnavailableException when the Venue gives no current answer, which the caller may retry
// later (ADR-0019); every call throws ExchangeServiceException when exchange-service refuses it,
// fails, or cannot be reached.
public interface ExchangeServiceClient {

  List<AssetResponse> assets();

  List<PairResponse> pairs();

  LimitsResponse limits(Asset send, Asset receive);

  // The amount is the Guest's text, such as 0.5, on the given side of the pair.
  EstimateResponse estimate(Asset send, Asset receive, Side side, String amount);
}
