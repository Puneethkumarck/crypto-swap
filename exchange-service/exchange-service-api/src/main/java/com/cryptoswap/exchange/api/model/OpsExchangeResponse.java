package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record OpsExchangeResponse(
  UUID exchangeId,
  ExchangeStatus status,
  ExchangeStage stage,
  Side side,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  String depositAddress,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String heldRefundAddress,
  Instant depositDeadline,
  Instant createdAt,
  boolean delayed,
  @Nullable OpsDepositResponse deposit,
  List<OpsVenueOrderResponse> venueOrders,
  List<OpsTransferResponse> transfers,
  List<StageHistoryResponse> stageHistory,
  ExchangeStatus ownStatus,
  List<OpsExtraDepositResponse> extraDeposits) {
}
