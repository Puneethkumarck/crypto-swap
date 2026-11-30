package com.cryptoswap.sample.domain.quote;

import java.util.List;

public class ViolatingDoubleInGenericAndArray {

  public int count(List<Double> rates, float[] weights) {
    return rates.size() + weights.length;
  }
}
