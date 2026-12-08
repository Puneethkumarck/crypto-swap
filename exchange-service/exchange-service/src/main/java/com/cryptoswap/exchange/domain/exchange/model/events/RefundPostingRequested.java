package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record RefundPostingRequested(UUID publicId, String reference, CryptoAmount deposit, CryptoAmount sent,
  CryptoAmount withheld, @Nullable CryptoAmount networkFee, boolean fromHoldingWallet) implements StateChangedEvent {

  public RefundPostingRequested(UUID publicId, String reference, CryptoAmount deposit, CryptoAmount sent,
    CryptoAmount withheld, @Nullable CryptoAmount networkFee) {
    this(publicId, reference, deposit, sent, withheld, networkFee, false);
  }

  public RefundPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(deposit, "deposit");
    Objects.requireNonNull(sent, "sent");
    Objects.requireNonNull(withheld, "withheld");
  }
}
