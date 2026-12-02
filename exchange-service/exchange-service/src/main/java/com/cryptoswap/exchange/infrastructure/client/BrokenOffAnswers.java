package com.cryptoswap.exchange.infrastructure.client;

import java.io.IOException;

// Feign gives a body read that fails for an I/O error (a reset, a broken chunk or a read timeout after
// the status line) the status of the headers that came, so a 200 that broke off looks like an answer.
// Jackson 3 reports a body that is not JSON with its own unchecked exceptions, so an IOException in the
// cause chain is the connection failing: the called service gave no answer (ADR-0019, #80).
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
