package com.cryptoswap.ledger.domain.posting.model.core;

// The accounts of the Ledger. An account's normal side is the side on which its balance is positive: what we hold
// and what we pay is debit-normal, what we earn and what we owe is credit-normal.
public enum Account {

  // Coins at our Deposit Addresses with the custody vendor.
  CUSTODY(Side.DEBIT),
  // Coins in our account on the Venue.
  VENUE(Side.DEBIT),
  // Unclaimed funds moved to the holding wallet.
  HOLDING_WALLET(Side.DEBIT),
  // Network fees we paid.
  NETWORK_FEES(Side.DEBIT),
  // Venue fees we paid.
  VENUE_FEES(Side.DEBIT),
  // Our earnings.
  MARGIN(Side.CREDIT),
  // What we owe Guests: deposits in transit, refunds pending and unclaimed funds.
  OWED_TO_GUESTS(Side.CREDIT),
  // What we owe the senders of deposits to addresses no Exchange holds, until they are returned.
  OWED_TO_UNKNOWN_SENDERS(Side.CREDIT);

  private final Side normalSide;

  Account(Side normalSide) {
    this.normalSide = normalSide;
  }

  public Side normalSide() {
    return normalSide;
  }
}
