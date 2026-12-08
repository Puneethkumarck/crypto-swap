package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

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
