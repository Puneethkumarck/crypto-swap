package com.cryptoswap.ledger.domain.posting.model.core;

public enum Account {

  CUSTODY(Side.DEBIT), VENUE(Side.DEBIT), HOLDING_WALLET(Side.DEBIT), NETWORK_FEES(Side.DEBIT), VENUE_FEES(
    Side.DEBIT), MARGIN(Side.CREDIT), OWED_TO_GUESTS(Side.CREDIT), OWED_TO_UNKNOWN_SENDERS(Side.CREDIT);

  private final Side normalSide;

  Account(Side normalSide) {
    this.normalSide = normalSide;
  }

  public Side normalSide() {
    return normalSide;
  }
}
