package com.cryptoswap.exchange.domain.exchange.model;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One Exchange as the Ops Console's search reads it from the search view (#36): enough to tell which Exchange a
// Guest is asking about, and never its action secret hash. transactionHash is the recorded deposit's, null before a
// deposit is recorded.
public record ExchangeSummary(
  UUID exchangeId,
  Exchange.Stage stage,
  CryptoAmount sendAmount,
  CryptoAmount receiveAmount,
  String depositAddress,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String transactionHash,
  Instant createdAt) {

  public ExchangeSummary {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(stage, "stage");
    Objects.requireNonNull(sendAmount, "sendAmount");
    Objects.requireNonNull(receiveAmount, "receiveAmount");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  public Exchange.Status status() {
    return stage.status();
  }
}
