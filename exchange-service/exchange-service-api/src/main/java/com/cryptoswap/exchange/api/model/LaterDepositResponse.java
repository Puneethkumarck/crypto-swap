package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record LaterDepositResponse(
  CryptoAmountResponse amount,
  Instant receivedAt,
  LaterDepositRefundState state,
  boolean delayed,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable CryptoAmountResponse refundedAmount,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String transactionHash) {
}
