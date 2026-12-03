package com.cryptoswap.exchange.domain.exchange.model.core;

// What custody-service's drop of a deposit's transfer means for an Exchange (#76): its deposit, still gaining
// confirmations, is dropped and the Exchange returns to Waiting; its deposit already has its confirmations, so
// nothing changes and an operator is alerted; or the Exchange holds no deposit of that transfer, so nothing changes.
public enum DropFit {
  RETURNS_TO_WAITING, AFTER_CONFIRMATION, NOT_RECORDED
}
