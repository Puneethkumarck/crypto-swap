package com.cryptoswap.sample.domain.exchange;

import java.time.LocalDate;
import java.time.ZoneOffset;

public class ViolatingZonedNow {

  public LocalDate today() {
    return LocalDate.now(ZoneOffset.UTC);
  }
}
