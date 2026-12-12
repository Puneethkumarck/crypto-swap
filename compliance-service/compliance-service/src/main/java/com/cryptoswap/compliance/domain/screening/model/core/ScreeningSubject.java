package com.cryptoswap.compliance.domain.screening.model.core;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What an address screening is for: an Exchange, or an unassigned deposit, which has none. */
public record ScreeningSubject(@Nullable UUID exchangeId, @Nullable UUID unassignedDepositId) {

  public ScreeningSubject {
    if ((exchangeId == null) == (unassignedDepositId == null)) {
      throw new IllegalArgumentException("A screening names exactly one of an Exchange and an unassigned deposit");
    }
  }

  public static ScreeningSubject exchange(UUID exchangeId) {
    return new ScreeningSubject(Objects.requireNonNull(exchangeId, "exchangeId"), null);
  }

  public static ScreeningSubject unassignedDeposit(UUID unassignedDepositId) {
    return new ScreeningSubject(null, Objects.requireNonNull(unassignedDepositId, "unassignedDepositId"));
  }

  @Override
  public String toString() {
    return exchangeId != null ? "Exchange " + exchangeId : "unassigned deposit " + unassignedDepositId;
  }
}
