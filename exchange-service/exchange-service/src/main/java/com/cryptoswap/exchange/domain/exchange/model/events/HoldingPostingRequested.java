package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An unclaimed deposit's confirmed move to the holding wallet is to be recorded in the Ledger (#34): the amount moved
// from custody to the holding wallet, still owed to the Guest; the amount withheld from the Guest for the move's
// network fee, in the deposit's Asset (zero for a token); and the network fee custody-service reported, in the Asset it
// is paid in, when it reported one. Published as a Posting request under the reference.
public record HoldingPostingRequested(UUID publicId, String reference, CryptoAmount moved, CryptoAmount withheld,
  @Nullable CryptoAmount networkFee) implements StateChangedEvent {

  public HoldingPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(moved, "moved");
    Objects.requireNonNull(withheld, "withheld");
  }
}
