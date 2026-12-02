package com.cryptoswap.custody.domain.transfer.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The one result of a transfer request: completed, with the vendor's transfer ID, the hash, the
// address the coins were sent to (the holding wallet's for a move to it) and the fee, when the
// vendor reported one; or failed, with the reason. key is the Kafka key the result travels under
// (ADR-0014).
public record TransferSettled(
  UUID publicId,
  String key,
  String idempotencyReference,
  TransferPurpose purpose,
  @Nullable UUID exchangeId,
  CryptoAmount amount,
  @Nullable String destinationAddress,
  @Nullable String depositTransferId,
  @Nullable String depositAddress,
  boolean completed,
  @Nullable String vendorTransferId,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String failureReason,
  Instant settledAt) implements StateChangedEvent {

  // The action of every transition into a final state, built from the settled transfer.
  public static TransferSettled of(Transfer transfer) {
    return new TransferSettled(transfer.publicId(), transfer.key(), transfer.idempotencyReference(),
      transfer.purpose(), transfer.exchangeId(), transfer.amount(),
      transfer.reportedDestination(),
      transfer.depositTransferId(), transfer.depositAddress(),
      transfer.getCurrentState() == Transfer.Status.CONFIRMATION_COMPLETED, transfer.vendorTransferId(),
      transfer.transactionHash(), transfer.networkFee(), transfer.failureReason(),
      Objects.requireNonNull(transfer.settledAt(), "a settled transfer has its time"));
  }
}
