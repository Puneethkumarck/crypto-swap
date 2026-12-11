package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExchangeResponse(
  UUID exchangeId,
  ExchangeStatus status,
  Asset send,
  Asset receive,
  Side side,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  String depositAddress,
  Instant depositDeadline,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable DepositResponse deposit,
  boolean delayed,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable VerifyingReason verifyingReason,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable PayoutResponse payout,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable FailedReason failedReason,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable RefundResponse refund,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ApprovalResponse approval,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ExchangeStatus ownStatus,
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable List<LaterDepositResponse> laterDeposits) {

  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout, @Nullable FailedReason failedReason, @Nullable RefundResponse refund,
    @Nullable ApprovalResponse approval, @Nullable ExchangeStatus ownStatus) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, failedReason, refund, approval, ownStatus, null);
  }

  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout, @Nullable FailedReason failedReason, @Nullable RefundResponse refund,
    @Nullable ApprovalResponse approval) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, failedReason, refund, approval, null, null);
  }

  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, null);
  }

  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, null, null);
  }

  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout, @Nullable FailedReason failedReason, @Nullable RefundResponse refund) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, failedReason, refund, null);
  }
}
