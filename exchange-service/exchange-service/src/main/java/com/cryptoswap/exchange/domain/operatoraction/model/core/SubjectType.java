package com.cryptoswap.exchange.domain.operatoraction.model.core;

// The kind of thing an operator acted on. CREATION is the creation of new Exchanges, for all pairs or
// one; EXCHANGE is one Exchange, whose reference is its Exchange ID (#36).
public enum SubjectType {
  CREATION, EXCHANGE
}
