package com.cryptoswap.ledger.domain.posting.model.core;

public enum Account {

  // @formatter:off
  CUSTODY(Counts.WHAT_WE_HOLD),
  VENUE(Counts.WHAT_WE_HOLD),
  HOLDING_WALLET(Counts.WHAT_WE_HOLD),
  NETWORK_FEES(Counts.WHAT_WE_PAY),
  VENUE_FEES(Counts.WHAT_WE_PAY),
  MARGIN(Counts.WHAT_WE_EARN),
  OWED_TO_GUESTS(Counts.WHAT_WE_OWE),
  OWED_TO_UNKNOWN_SENDERS(Counts.WHAT_WE_OWE),
  LOSSES(Counts.WHAT_WE_LOSE);
  // @formatter:on

  private final Side normalSide;

  Account(Counts counts) {
    this.normalSide = counts.balancePositiveOn;
  }

  public Side normalSide() {
    return normalSide;
  }

  private enum Counts {

    WHAT_WE_HOLD(Side.DEBIT), WHAT_WE_PAY(Side.DEBIT), WHAT_WE_EARN(Side.CREDIT), WHAT_WE_OWE(
      Side.CREDIT), WHAT_WE_LOSE(Side.DEBIT);

    private final Side balancePositiveOn;

    Counts(Side balancePositiveOn) {
      this.balancePositiveOn = balancePositiveOn;
    }
  }
}
