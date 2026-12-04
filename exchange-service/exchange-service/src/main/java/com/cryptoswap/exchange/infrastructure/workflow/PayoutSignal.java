package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// venue-service's result for the Exchange's payout withdrawal, as the Exchange Workflow receives it in a signal
// (ADR-0024): the reference of the request it answers, the outcome, the amount withdrawn and, for a completed
// withdrawal, the hash and the Venue's fee, both amounts in the one Asset, in plain values so Temporal's data
// converter writes them to the Workflow's history as they are. PayoutSignalMapper maps it.
public record PayoutSignal(
  String reference,
  PayoutOutcome outcome,
  Asset asset,
  BigDecimal amount,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable BigDecimal fee,
  @Nullable String failureReason) {

  public PayoutSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(amount, "amount");
  }

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
