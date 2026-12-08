package com.cryptoswap.venue.domain.withdrawal.model.core;

import java.math.BigDecimal;
import java.util.Objects;

public sealed interface VenueWithdrawalStatus {

  record Pending() implements VenueWithdrawalStatus {
  }

  record Completed(String transactionHash, BigDecimal fee) implements VenueWithdrawalStatus {

    public Completed {
      Objects.requireNonNull(transactionHash, "transactionHash");
      Objects.requireNonNull(fee, "fee");
      if (fee.signum() < 0) {
        throw new IllegalArgumentException("A withdrawal fee is not negative, got " + fee.toPlainString());
      }
    }
  }

  record Failed(String reason) implements VenueWithdrawalStatus {

    public Failed {
      Objects.requireNonNull(reason, "reason");
    }
  }

  record Unusable(String reason) implements VenueWithdrawalStatus {

    public Unusable {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
