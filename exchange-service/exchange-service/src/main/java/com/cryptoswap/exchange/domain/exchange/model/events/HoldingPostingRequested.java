package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record HoldingPostingRequested(UUID publicId, String reference, CryptoAmount moved, CryptoAmount withheld,
  @Nullable CryptoAmount networkFee) implements StateChangedEvent {

  public HoldingPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(moved, "moved");
    Objects.requireNonNull(withheld, "withheld");
  }
}
