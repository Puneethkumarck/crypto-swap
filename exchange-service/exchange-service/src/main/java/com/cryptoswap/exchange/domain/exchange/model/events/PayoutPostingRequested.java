package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's confirmed payout is to be recorded in the Ledger (#28), in the Asset received: the amount the Guest
// received, the Venue's network fee, the Venue fees of every completed Venue Order, and the Margin. The Guest bears
// both fees, so the Posting withholds them from what is owed to the Guest (#126); the Margin is what is left owed to
// the Guest after that: the gross proceeds less the amount paid out and both fees. The fees may be zero. Published as
// a Posting request under the reference.
public record PayoutPostingRequested(UUID publicId, String reference, CryptoAmount paidOut, CryptoAmount networkFee,
  CryptoAmount venueFees, CryptoAmount margin) implements StateChangedEvent {

  public PayoutPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(paidOut, "paidOut");
    Objects.requireNonNull(networkFee, "networkFee");
    Objects.requireNonNull(venueFees, "venueFees");
    Objects.requireNonNull(margin, "margin");
  }
}
