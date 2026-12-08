package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

public record RefundResponse(
  RefundState state,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable CryptoAmountResponse amount,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String transactionHash) {
}
