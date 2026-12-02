package com.cryptoswap.exchange.api.model;

// Our internal position of an Exchange, shown only in the Ops Console (#3: the API for Guests exposes Status only).
// Every Stage maps to exactly one Status.
public enum ExchangeStage {
  AWAITING_DEPOSIT, DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD, EXPIRED
}
