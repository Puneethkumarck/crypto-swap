package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import java.util.Objects;

public record UnassignedDepositPosted(String depositAddress, String reference, PostingOutcome outcome) {

  public UnassignedDepositPosted {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }
}
