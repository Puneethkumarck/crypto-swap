package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

// The refund of an Exchange that cannot complete, as a Guest sees it (#30): where it stands, the amount sent to the
// Refund Address once the transfer is requested (the deposit less the network fee for BTC and ETH, the whole deposit
// for a token), and the transaction's hash on the chain of the Asset sent once it is confirmed. It never carries the
// Refund Address.
public record RefundResponse(
  RefundState state,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable CryptoAmountResponse amount,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String transactionHash) {
}
