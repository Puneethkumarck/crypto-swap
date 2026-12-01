package com.cryptoswap.venue.domain.common.model;

import java.util.Objects;

// Who made a change. venue-service has no users, so every change it records is the system's.
public record UserDetails(String name) {

  public static final UserDetails SYSTEM_USER = new UserDetails("system");

  public UserDetails {
    Objects.requireNonNull(name, "name");
  }
}
