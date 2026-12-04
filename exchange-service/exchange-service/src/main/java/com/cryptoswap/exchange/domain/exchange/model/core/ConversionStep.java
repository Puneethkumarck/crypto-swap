package com.cryptoswap.exchange.domain.exchange.model.core;

// What follows a settled Venue Order, for the Exchange Workflow: the Exchange stops for an operator, or the order's
// Posting is requested when it has anything to record, and a further order sells its tradable remainder when there
// is one. Conversion ends when nothing is left that can sell.
public enum ConversionStep {

  STOP(false, false), POST_THEN_REPRICE(true, true), POST_THEN_END(true, false), REPRICE(false, true), END(false,
    false);

  private final boolean posts;
  private final boolean reprices;

  ConversionStep(boolean posts, boolean reprices) {
    this.posts = posts;
    this.reprices = reprices;
  }

  // The step after a completed order.
  public static ConversionStep afterCompleted(boolean posts, boolean reprices) {
    if (posts) {
      return reprices ? POST_THEN_REPRICE : POST_THEN_END;
    }
    return reprices ? REPRICE : END;
  }

  // Whether the order's Posting is requested next.
  public boolean posts() {
    return posts;
  }

  // Whether a further order follows, once any Posting is recorded.
  public boolean reprices() {
    return reprices;
  }
}
