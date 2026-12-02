package com.cryptoswap.exchange.application.security;

import java.util.Objects;

// The operator an ops request acts as: the name of the configuration entry its key matched (ADR-0025).
public record Operator(String name) {

  public Operator {
    Objects.requireNonNull(name, "name");
  }
}
