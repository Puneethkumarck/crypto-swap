package com.cryptoswap.exchange.domain.operatoraction.model.core;

// The kind of thing an operator acted on. CREATION is the creation of new Exchanges, for all pairs or
// one; EXCHANGE is one Exchange, whose reference is its Exchange ID (#36); UNASSIGNED_DEPOSIT is one deposit to an
// address no Exchange held, whose reference is its ID (#44).
public enum SubjectType {
  CREATION, EXCHANGE, UNASSIGNED_DEPOSIT
}
