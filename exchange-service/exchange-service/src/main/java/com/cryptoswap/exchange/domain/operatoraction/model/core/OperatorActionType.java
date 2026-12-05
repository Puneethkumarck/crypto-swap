package com.cryptoswap.exchange.domain.operatoraction.model.core;

// What an operator did. Later Ops Console actions (#36 on) add their own.
public enum OperatorActionType {
  PAUSE_CREATION, RESUME_CREATION, RETURN_UNASSIGNED_DEPOSIT, SET_REFUND_ADDRESS, REISSUE_ACTION_LINK
}
