package com.cryptoswap.exchange.api.model;

// What an operator did; later Ops Console actions add their own.
public enum OperatorActionType {
  PAUSE_CREATION, RESUME_CREATION, RETURN_UNASSIGNED_DEPOSIT, SET_REFUND_ADDRESS, REISSUE_ACTION_LINK
}
