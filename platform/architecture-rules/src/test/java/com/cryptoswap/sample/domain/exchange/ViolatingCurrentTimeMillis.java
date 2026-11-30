package com.cryptoswap.sample.domain.exchange;

public class ViolatingCurrentTimeMillis {

  public long ageInMillis(long createdAtMillis) {
    return System.currentTimeMillis() - createdAtMillis;
  }
}
