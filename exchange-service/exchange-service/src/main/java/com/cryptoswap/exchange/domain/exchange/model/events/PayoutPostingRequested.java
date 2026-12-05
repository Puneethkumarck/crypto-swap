package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's confirmed payout is to be recorded in the Ledger (#28), in the Asset received: the amount the Guest
// received, the Venue's network fee, and the Margin, what the Exchange owed the Guest and did not pay out (the gross
// proceeds of its Venue Orders less the amount paid out). The fee may be zero. Published as a Posting request under
// the reference.
public record PayoutPostingRequested(UUID publicId, String reference, CryptoAmount paidOut, CryptoAmount networkFee,
  CryptoAmount margin) implements StateChangedEvent {

  public PayoutPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(paidOut, "paidOut");
    Objects.requireNonNull(networkFee, "networkFee");
    Objects.requireNonNull(margin, "margin");
  }
}
