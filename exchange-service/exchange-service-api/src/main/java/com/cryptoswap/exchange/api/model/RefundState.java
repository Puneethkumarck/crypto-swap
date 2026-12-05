package com.cryptoswap.exchange.api.model;

// Where the refund of an Exchange that cannot complete stands, as a Guest is told it (#30). REFUNDING: the refund to
// the Refund Address is requested and not confirmed, or waits for an operator. REFUNDED: the transfer is confirmed.
// NOTHING_TO_REFUND: the deposit is no larger than the network fee for returning it. NO_REFUND_ADDRESS: no Refund
// Address is on file, so nothing was sent.
public enum RefundState {
  REFUNDING, REFUNDED, NOTHING_TO_REFUND, NO_REFUND_ADDRESS
}
