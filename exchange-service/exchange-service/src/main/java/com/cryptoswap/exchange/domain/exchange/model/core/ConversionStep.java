package com.cryptoswap.exchange.domain.exchange.model.core;

public enum ConversionStep {

  STOP(false, false), POST_THEN_REPRICE(true, true), POST_THEN_END(true, false), REPRICE(false, true), END(false,
    false);

  private final boolean posts;
  private final boolean reprices;

  ConversionStep(boolean posts, boolean reprices) {
    this.posts = posts;
    this.reprices = reprices;
  }

  public static ConversionStep afterCompleted(boolean posts, boolean reprices) {
    if (posts) {
      return reprices ? POST_THEN_REPRICE : POST_THEN_END;
    }
    return reprices ? REPRICE : END;
  }

  public boolean posts() {
    return posts;
  }

  public boolean reprices() {
    return reprices;
  }
}
