package com.cryptoswap.exchange.api.model;

// The kind of thing an operator acted on: CREATION is the creation of new Exchanges, for all pairs or
// one, with the subject ALL or a pair such as BTC-ETH; EXCHANGE is one Exchange, with its Exchange ID as
// the subject; UNASSIGNED_DEPOSIT is one deposit to an address no Exchange held, with its ID as the subject.
public enum SubjectType {
  CREATION, EXCHANGE, UNASSIGNED_DEPOSIT
}
