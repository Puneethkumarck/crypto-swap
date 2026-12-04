package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// venue-service's result for one of the Exchange's Venue Orders, as the Exchange Workflow receives it in a signal
// (ADR-0024): the reference of the request it answers, the outcome and, for a completed order, its figures, those in
// the Asset sent with sendAsset and those in the Asset received with receiveAsset, in plain values so Temporal's data
// converter writes them to the Workflow's history as they are. VenueOrderSignalMapper maps it.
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

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
