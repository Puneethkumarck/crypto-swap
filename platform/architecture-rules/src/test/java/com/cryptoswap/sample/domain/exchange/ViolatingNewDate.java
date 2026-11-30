package com.cryptoswap.sample.domain.exchange;

import java.util.Date;

public class ViolatingNewDate {

  // Error Prone rejects java.util.Date on its own; the Clock rule must reject it too.
  @SuppressWarnings("JavaUtilDate")
  public Date createdAt() {
    return new Date();
  }
}
