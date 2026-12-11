package com.cryptoswap.exchange.domain.exchange.model;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExchangeSummary(
  UUID exchangeId,
  Exchange.Stage stage,
  int openExtraDeposits,
  int refundPendingExtraDeposits,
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
    if (openExtraDeposits > 0) {
      return Exchange.Status.VERIFYING;
    }
    return refundPendingExtraDeposits > 0 ? Exchange.Status.REFUND_PENDING : stage.status();
  }
}
