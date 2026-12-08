package com.cryptoswap.venue.domain.venueorder.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.UnsupportedPairException;
import java.util.Objects;
import java.util.UUID;

public record PlaceVenueOrder(UUID exchangeId, String idempotencyReference, CryptoAmount amount,
  Asset receiveAsset) {

  public PlaceVenueOrder {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(receiveAsset, "receiveAsset");
    if (amount.asset() == receiveAsset) {
      throw UnsupportedPairException.sameAssetOnBothSides(receiveAsset);
    }
    if (!amount.isPositive()) {
      throw new IllegalArgumentException(
        "A Venue Order sells a positive amount, got " + amount.value().toPlainString());
    }
  }
}
