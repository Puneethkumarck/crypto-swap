package com.cryptoswap.exchange.application.security;

import java.util.Objects;

public record Operator(String name) {

  public Operator {
    Objects.requireNonNull(name, "name");
  }
}
