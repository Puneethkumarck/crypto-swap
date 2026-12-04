package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderState;
import org.jspecify.annotations.Nullable;

// One Venue Order an Exchange recorded, an element of the JSON array in its row's venue_orders column, as the sweep
// is stored. Amounts are decimal strings, since a JSON number may be read back as a double and lose digits; sold,
// unfilled and tradableRemainder are in the Asset sent, proceeds and venueFee in the Asset received.
public record VenueOrderJson(
  int number,
  String reference,
  String amount,
  Asset asset,
  Asset receiveAsset,
  VenueOrderState state,
  @Nullable String venueOrderReference,
  @Nullable String sold,
  @Nullable String unfilled,
  @Nullable String tradableRemainder,
  @Nullable String proceeds,
  @Nullable String venueFee,
  @Nullable String failureReason) {
}
