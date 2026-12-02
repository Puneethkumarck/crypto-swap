package com.cryptoswap.exchange.api.model;

// What a Guest sees of an Exchange's progress.
public enum ExchangeStatus {
  WAITING, CONFIRMING, EXCHANGING, SENDING, FINISHED, AWAITING_APPROVAL, VERIFYING, FAILED, REFUND_PENDING, REFUNDED, EXPIRED
}
