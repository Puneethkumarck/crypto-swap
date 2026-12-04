package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// custody-service's result for one of the Exchange's transfers, as the Exchange Workflow receives it in a signal
// (ADR-0024): the reference of the request it answers, the outcome, the hash and the network fee in its Asset, in
// plain values so Temporal's data converter writes them to the Workflow's history as they are. TransferSignalMapper
// maps it.
public record TransferSignal(
  String reference,
  TransferOutcome outcome,
  @Nullable String transactionHash,
  @Nullable BigDecimal networkFee,
  @Nullable Asset networkFeeAsset) {

  public TransferSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
