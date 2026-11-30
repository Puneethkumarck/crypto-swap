package com.cryptoswap.sample.domain.exchange;

import java.time.Instant;

public class ViolatingInstantNow {

  public Instant expiresAt() {
    return Instant.now().plusSeconds(900);
  }
}
