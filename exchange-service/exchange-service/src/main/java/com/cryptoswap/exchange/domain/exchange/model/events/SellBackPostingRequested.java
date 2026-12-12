package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record SellBackPostingRequested(UUID publicId, String reference, int number, CryptoAmount sold,
  CryptoAmount proceeds, CryptoAmount venueFee, CryptoAmount leftover, CryptoAmount withheldVenueFees)
  implements
    StateChangedEvent {

  public SellBackPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(sold, "sold");
    Objects.requireNonNull(proceeds, "proceeds");
    Objects.requireNonNull(venueFee, "venueFee");
    Objects.requireNonNull(leftover, "leftover");
    Objects.requireNonNull(withheldVenueFees, "withheldVenueFees");
  }
}
