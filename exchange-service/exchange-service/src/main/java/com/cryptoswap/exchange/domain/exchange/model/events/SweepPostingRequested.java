package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An Exchange's sweep is to be recorded in the Ledger once the Venue has credited it: the amount moved from custody
// to the Venue and, when custody-service reported it, the network fee custody paid, in its own Asset (#3, story 85).
// Published as a Posting request under the reference.
public record SweepPostingRequested(UUID publicId, String reference, CryptoAmount amount,
  @Nullable CryptoAmount networkFee) implements StateChangedEvent {

  public SweepPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
  }
}
