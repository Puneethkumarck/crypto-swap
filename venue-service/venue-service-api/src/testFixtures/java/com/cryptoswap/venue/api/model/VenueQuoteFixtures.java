package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.Map;

@NoArgsConstructor(access = PRIVATE)
public final class VenueQuoteFixtures {

  // BTC to ETH from the ETHBTC market at 0.06, with Binance's limits and fees of 2026-11-30.
  public static final VenueQuoteResponse BTC_ETH_QUOTE_RESPONSE = new VenueQuoteResponse(Asset.BTC, Asset.ETH,
    "16.666666666666666666", new CryptoAmountResponse("0.0001", Asset.BTC), new CryptoAmountResponse("6000", Asset.BTC),
    "0.001", new CryptoAmountResponse("0.0008", Asset.ETH));

  public static final ApiError VENUE_UNAVAILABLE_ERROR = new ApiError("CSW-VEN-0003", "SERVICE_UNAVAILABLE",
    "Service Unavailable", new ApiError.Detail("https://errors.test/venue/CSW-VEN-0003", Map.of()));

  public static final ApiError UNSUPPORTED_PAIR_ERROR = new ApiError("CSW-VEN-0001", "BAD_REQUEST",
    "A pair needs two different Assets, got ETH and ETH",
    new ApiError.Detail("https://errors.test/venue/CSW-VEN-0001", Map.of()));
}
