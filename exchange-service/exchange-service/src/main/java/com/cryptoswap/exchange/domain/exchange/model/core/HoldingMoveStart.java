package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What the Activity that asks for the move to the holding wallet decided from the Exchange record when the Workflow's
// timer fired (#34): the move requested, with its wait; a Refund Address on file, to be refunded as on the signal; or
// a deposit too small to move, so nothing will be refunded; or the move could not be requested and the Exchange
// stopped for an operator.
public record HoldingMoveStart(Kind kind, @Nullable ResultWait resultWait) {

  public enum Kind {
    MOVE_REQUESTED, ADDRESS_ON_FILE, NOTHING_TO_MOVE, STOPPED
  }

  public HoldingMoveStart {
    Objects.requireNonNull(kind, "kind");
    if ((kind == Kind.MOVE_REQUESTED) != (resultWait != null)) {
      throw new IllegalArgumentException("Only a requested move has a wait, got " + kind);
    }
  }

  public static HoldingMoveStart requested(ResultWait wait) {
    return new HoldingMoveStart(Kind.MOVE_REQUESTED, Objects.requireNonNull(wait, "wait"));
  }

  public static HoldingMoveStart addressOnFile() {
    return new HoldingMoveStart(Kind.ADDRESS_ON_FILE, null);
  }

  public static HoldingMoveStart nothingToMove() {
    return new HoldingMoveStart(Kind.NOTHING_TO_MOVE, null);
  }

  public static HoldingMoveStart stopped() {
    return new HoldingMoveStart(Kind.STOPPED, null);
  }
}
