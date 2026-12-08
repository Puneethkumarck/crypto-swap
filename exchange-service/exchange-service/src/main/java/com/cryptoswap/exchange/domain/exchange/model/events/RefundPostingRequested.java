package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An Exchange's confirmed refund is to be recorded in the Ledger (#30): the deposit, no longer owed to the Guest (once
// moved to the holding wallet, the amount moved, #34); the amount sent from custody, or from the holding wallet; the
// amount withheld for the network fee, in the deposit's Asset (zero for a token); and the network fee custody-service
// reported, in the Asset it is paid in, when it reported one. Published as a Posting request under the reference.
public record RefundPostingRequested(UUID publicId, String reference, CryptoAmount deposit, CryptoAmount sent,
  CryptoAmount withheld, @Nullable CryptoAmount networkFee, boolean fromHoldingWallet) implements StateChangedEvent {

  // A refund sent from custody, the Deposit Address the deposit arrived at.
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
