package com.cryptoswap.custody.domain.transfer.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.InvalidTransferRequestException;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A request to move coins out of custody. Which fields it carries depends on its purpose: every
// purpose but RETURN_DEPOSIT names an Exchange; every purpose but MOVE_TO_HOLDING names a
// destination; only RETURN_DEPOSIT names a deposit, by the vendor's transfer ID and its Deposit
// Address. A request that breaks this throws InvalidTransferRequestException, which is never
// retried.
public record RequestTransfer(
  String idempotencyReference,
  TransferPurpose purpose,
  @Nullable UUID exchangeId,
  CryptoAmount amount,
  @Nullable String destinationAddress,
  @Nullable String depositTransferId,
  @Nullable String depositAddress) {

  public RequestTransfer {
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(purpose, "purpose");
    Objects.requireNonNull(amount, "amount");
    if (amount.value().signum() <= 0) {
      throw InvalidTransferRequestException.of(idempotencyReference, "the amount must be positive");
    }
    if (!purpose.returnsDeposit() && exchangeId == null) {
      throw InvalidTransferRequestException.of(idempotencyReference, purpose + " needs an Exchange ID");
    }
    if (purpose.sendsToHolding() != (destinationAddress == null)) {
      throw InvalidTransferRequestException.of(idempotencyReference, purpose.sendsToHolding()
        ? "a move to the holding wallet names no destination"
        : purpose + " needs a destination address");
    }
    var namesAnyDeposit = depositTransferId != null || depositAddress != null;
    var namesWholeDeposit = depositTransferId != null && depositAddress != null;
    if (purpose.returnsDeposit() ? !namesWholeDeposit : namesAnyDeposit) {
      throw InvalidTransferRequestException.of(idempotencyReference, purpose.returnsDeposit()
        ? "a return names the deposit's transfer ID and Deposit Address"
        : purpose + " names no deposit");
    }
  }
}
