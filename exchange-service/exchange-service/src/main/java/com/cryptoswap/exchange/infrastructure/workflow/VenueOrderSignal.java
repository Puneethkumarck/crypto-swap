package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record VenueOrderSignal(
  String reference,
  VenueOrderOutcome outcome,
  @Nullable String venueOrderReference,
  @Nullable Asset sendAsset,
  @Nullable BigDecimal sold,
  @Nullable BigDecimal unfilled,
  @Nullable BigDecimal tradableRemainder,
  @Nullable Asset receiveAsset,
  @Nullable BigDecimal proceeds,
  @Nullable BigDecimal venueFee,
  @Nullable String failureReason) {

  public VenueOrderSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
