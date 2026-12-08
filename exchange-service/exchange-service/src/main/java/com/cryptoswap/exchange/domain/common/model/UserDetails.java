package com.cryptoswap.exchange.domain.common.model;

import java.util.Objects;

public record UserDetails(String name) {

  public static final UserDetails SYSTEM_USER = new UserDetails("system");

  public UserDetails {
    Objects.requireNonNull(name, "name");
  }
}
