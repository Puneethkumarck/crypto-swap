package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

// The new Estimate an Exchange in Awaiting Approval asks the Guest to answer (#32): the amount received, what it gets
// at the new Estimate, the deadline for the answer, and the answer once given. The original Estimate is the
// Exchange's amount to send and its Estimate.
public record ApprovalResponse(
  CryptoAmountResponse received,
  CryptoAmountResponse receive,
  Instant deadline,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ApprovalAnswer answer) {
}
