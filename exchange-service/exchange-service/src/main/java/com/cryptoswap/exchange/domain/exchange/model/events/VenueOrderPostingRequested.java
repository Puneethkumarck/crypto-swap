package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// One of an Exchange's completed Venue Orders is to be recorded in the Ledger (#26): what it sold, in the Asset sent,
// its gross proceeds and the Venue's fee, in the Asset received, and its leftover, the part left unfilled that no
// further order can sell, which the Exchange keeps as Margin. Any of them may be zero. Published as a Posting request
// under the reference; number is the order's within the Exchange.
public record VenueOrderPostingRequested(UUID publicId, String reference, int number, CryptoAmount sold,
  CryptoAmount proceeds, CryptoAmount venueFee, CryptoAmount leftover) implements StateChangedEvent {

  public VenueOrderPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(sold, "sold");
    Objects.requireNonNull(proceeds, "proceeds");
    Objects.requireNonNull(venueFee, "venueFee");
    Objects.requireNonNull(leftover, "leftover");
  }
}
