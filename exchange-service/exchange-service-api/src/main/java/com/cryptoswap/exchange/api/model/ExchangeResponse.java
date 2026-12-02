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
// Deposit Address, no secret and nothing of the screening but that reason.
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
  @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable VerifyingReason verifyingReason) {
}
