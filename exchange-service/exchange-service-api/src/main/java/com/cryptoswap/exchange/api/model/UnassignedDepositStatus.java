package com.cryptoswap.exchange.api.model;

// Where an unassigned deposit is: confirming, confirmed or dropped; its Posting in the Ledger triggered, completed or
// failed; its return triggered, completed or failed; and its return's Posting triggered, completed or failed. A
// deposit can be returned when its Posting is completed or its last return failed.
public enum UnassignedDepositStatus {
  CONFIRMING,
  CONFIRMED,
  DROPPED,
  DEPOSIT_POSTING_TRIGGERED,
  DEPOSIT_POSTING_COMPLETED,
  DEPOSIT_POSTING_FAILED,
  RETURN_TRIGGERED,
  RETURN_COMPLETED,
  RETURN_FAILED,
  RETURN_POSTING_TRIGGERED,
  RETURN_POSTING_COMPLETED,
  RETURN_POSTING_FAILED
}
