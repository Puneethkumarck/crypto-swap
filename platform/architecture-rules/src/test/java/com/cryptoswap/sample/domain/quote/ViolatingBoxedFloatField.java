package com.cryptoswap.sample.domain.quote;

public class ViolatingBoxedFloatField {

  private final Float rate = 1.5f;

  public String describe() {
    return "rate " + rate;
  }
}
