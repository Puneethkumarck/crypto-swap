package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An Exchange as a Guest sees it, on creation and when read by Exchange ID: its Status, never its
// internal Stage (ADR-0012). sendAmount is the amount to send to the Deposit Address before the
// deposit deadline; receiveAmount is the Estimate, which on a floating rate is not a guarantee
// (ADR-0003). deposit is the deposit once one is recorded, absent from the JSON before (#18). delayed is true while
// the Exchange waits for an operator because a step took longer than it should (ADR-0024). verifyingReason says
// why an Exchange in Verifying is held, and is absent from the JSON outside Verifying. It carries no address but the
// Deposit Address, no secret and nothing of the screening but that reason. payout is the payout once the Venue
// confirmed it, with its transaction hash and the amount the Guest received, absent from the JSON before (#28).
// failedReason and refund say why an Exchange that cannot complete is refunded and where its refund stands, both
// absent from the JSON until a refund is due (#30). approval is the new Estimate an Exchange in Awaiting Approval asks
// the Guest to answer, absent from the JSON outside Awaiting Approval (#32). Each was added after the first contract, so the later fields come
// last and the earlier constructors are kept.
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
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ApprovalResponse approval) {

  // The constructor of the contract before payout, kept so the contract only gains members.
  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, null);
  }

  // The constructor of the contract before the refund, kept so the contract only gains members.
  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, null, null);
  }

  // The constructor of the contract before the approval, kept so the contract only gains members.
  public ExchangeResponse(UUID exchangeId, ExchangeStatus status, Asset send, Asset receive, Side side,
    CryptoAmountResponse sendAmount, CryptoAmountResponse receiveAmount, String depositAddress, Instant depositDeadline,
    @Nullable DepositResponse deposit, boolean delayed, @Nullable VerifyingReason verifyingReason,
    @Nullable PayoutResponse payout, @Nullable FailedReason failedReason, @Nullable RefundResponse refund) {
    this(exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline, deposit,
      delayed, verifyingReason, payout, failedReason, refund, null);
  }
}
