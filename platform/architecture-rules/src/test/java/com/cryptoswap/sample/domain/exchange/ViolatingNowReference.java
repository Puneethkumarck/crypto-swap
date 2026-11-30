package com.cryptoswap.sample.domain.exchange;

import java.time.Instant;
import java.util.function.Supplier;

public class ViolatingNowReference {

  public Supplier<Instant> timeSource() {
    return Instant::now;
  }
}
