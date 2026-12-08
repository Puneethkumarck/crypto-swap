package com.cryptoswap.exchange.infrastructure.client;

import java.io.IOException;

public final class BrokenOffAnswers {

  private BrokenOffAnswers() {
  }

  public static boolean brokenOff(Throwable failure) {
    for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof IOException) {
        return true;
      }
    }
    return false;
  }
}
