package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ApprovalResponse(
  CryptoAmountResponse received,
  CryptoAmountResponse receive,
  Instant deadline,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ApprovalAnswer answer) {
}
