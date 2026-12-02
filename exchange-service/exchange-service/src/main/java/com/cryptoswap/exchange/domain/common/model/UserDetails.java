package com.cryptoswap.exchange.domain.common.model;

import java.util.Objects;

// Who made a change: an operator, named by the configuration entry whose key admitted the request
// (ADR-0025), or the system for a change no operator made.
public record UserDetails(String name) {

  public static final UserDetails SYSTEM_USER = new UserDetails("system");

  public UserDetails {
    Objects.requireNonNull(name, "name");
  }
}
