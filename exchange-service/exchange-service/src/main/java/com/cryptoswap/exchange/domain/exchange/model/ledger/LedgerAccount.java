package com.cryptoswap.exchange.domain.exchange.model.ledger;

// An account of the Ledger, as ledger-service keeps it.
public enum LedgerAccount {
  CUSTODY, VENUE, HOLDING_WALLET, NETWORK_FEES, VENUE_FEES, MARGIN, OWED_TO_GUESTS, OWED_TO_UNKNOWN_SENDERS
}
