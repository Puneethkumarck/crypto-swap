package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record RefundScreening(
  int number,
  String reference,
  String address,
  RefundScreeningState state,
  @Nullable ScreeningDecision decision) {

  public RefundScreening {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(state, "state");
    if (number < 1) {
      throw new IllegalArgumentException("A refund screening's number is 1 or more, got " + number);
    }
    if ((state == RefundScreeningState.REQUESTED) != (decision == null)) {
      throw new IllegalArgumentException("A refund screening has a decision once it is decided, got %s with %s"
        .formatted(state, decision));
    }
    if (state == RefundScreeningState.PROCEEDED && decision != ScreeningDecision.PROCEED) {
      throw new IllegalArgumentException("A refund screening proceeds only on a proceed, got " + decision);
    }
    if (state == RefundScreeningState.STOPPED && decision == ScreeningDecision.PROCEED) {
      throw new IllegalArgumentException("A refund screening stops on any decision but a proceed");
    }
  }

  public static RefundScreening requested(int number, String reference, String address) {
    return new RefundScreening(number, reference, address, RefundScreeningState.REQUESTED, null);
  }

  public RefundScreening decided(ScreeningDecision decided) {
    var next = decided == ScreeningDecision.PROCEED ? RefundScreeningState.PROCEEDED : RefundScreeningState.STOPPED;
    return new RefundScreening(number, reference, address, next, decided);
  }

  public boolean isAwaited() {
    return state == RefundScreeningState.REQUESTED;
  }

  public boolean screens(String reference, @Nullable String addressOnFile) {
    return this.reference.equals(reference) && address.equals(addressOnFile);
  }
}
