package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
