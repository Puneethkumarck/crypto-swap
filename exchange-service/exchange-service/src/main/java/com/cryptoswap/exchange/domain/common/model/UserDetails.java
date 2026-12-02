package com.cryptoswap.exchange.domain.common.model;

import java.util.Objects;

// Who made a change. exchange-service has no operator yet, so every change it records is the system's.
public record UserDetails(String name) {

  public static final UserDetails SYSTEM_USER = new UserDetails("system");

  public UserDetails {
    Objects.requireNonNull(name, "name");
  }
}
