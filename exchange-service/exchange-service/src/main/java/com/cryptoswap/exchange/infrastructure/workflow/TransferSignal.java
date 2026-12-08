package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
