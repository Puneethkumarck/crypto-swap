package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An Exchange as a Guest sees it, on creation and when read by Exchange ID: its Status, never its
// internal Stage (ADR-0012). sendAmount is the amount to send to the Deposit Address before the
// deposit deadline; receiveAmount is the Estimate, which on a floating rate is not a guarantee
// (ADR-0003). deposit is the deposit once one is recorded, null before (#18). It carries no address but the
// Deposit Address, and no secret.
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
  @Nullable DepositResponse deposit) {
}
