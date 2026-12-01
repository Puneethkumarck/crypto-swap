package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.EventHandler;
import com.cryptoswap.custody.domain.address.AddressValidator;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

// Moves coins out of custody once per request (ADR-0004). It records the request first, then asks
// the custody vendor with no transaction open, then settles the transfer. A transfer an earlier
// delivery left in flight is looked up at the vendor by its dedupe key before anything is sent, so
// a redelivery never sends twice. Only a definite refusal of a first attempt fails a transfer:
// when the vendor is unavailable, has not confirmed the send, or refuses a send an earlier attempt
// may have made, the transfer stays in flight and the exception goes back to the consumer, which
// tries the request again and at last dead-letters it for an operator.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferService implements EventHandler<RequestTransfer> {

  static final String INVALID_DESTINATION = "The destination address is not valid for %s";
  static final String UNKNOWN_DEPOSIT = "No deposit %s to %s is recorded";
  static final String DEPOSIT_OF_ANOTHER_ASSET = "The deposit is in %s, not %s";
  static final String DEPOSIT_OF_ANOTHER_EXCHANGE = "The deposit was not made to this Exchange's Deposit Address";
  static final String MORE_THAN_THE_DEPOSIT = "The amount %s is more than the deposit of %s";
  static final String RETURNED_ALREADY = "The deposit is returned by transfer %s";

  private final TransferCommandHandler commandHandler;
  private final Wallet wallet;
  private final AddressValidator addressValidator;
  private final DepositRepository deposits;
  private final TransferRepository transfers;

  @Override
  public void handle(RequestTransfer request) {
    var recorded = commandHandler.record(request);
    var transfer = recorded.transfer();
    if (!transfer.isInFlight()) {
      return;
    }
    try {
      if (recorded.resumed()) {
        var earlier = wallet.findSent(transfer.order());
        if (earlier.isPresent()) {
          log.info("Transfer found at the vendor under its dedupe key transferId={}", transfer.publicId());
          settle(transfer, earlier.get());
          return;
        }
      }
      var refusal = refusalOf(transfer);
      if (refusal.isEmpty() && transfer.purpose().returnsDeposit()) {
        refusal = holdDeposit(transfer);
      }
      if (refusal.isPresent()) {
        commandHandler.fail(transfer.publicId(), refusal.get());
        return;
      }
      var answer = wallet.send(transfer.order());
      if (recorded.resumed() && answer instanceof VendorSend.Refused refused) {
        // An earlier attempt may have reached the vendor (a send waiting for approval is not yet a
        // transfer), so a refusal now does not prove nothing was sent.
        throw TransferUnconfirmedException.of(transfer.order().dedupeKey(),
          "the vendor refused a send an earlier attempt may have made: " + refused.reason());
      }
      settle(transfer, answer);
    } catch (RuntimeException e) {
      commandHandler.unclaim(transfer.publicId());
      log.warn("Transfer left in flight, to be tried again transferId={} reference={} cause={}", transfer.publicId(),
        transfer.idempotencyReference(), e.getMessage());
      throw e;
    }
  }

  private void settle(Transfer transfer, VendorSend answer) {
    switch (answer) {
      case VendorSend.Sent sent -> commandHandler.complete(transfer.publicId(), sent.transfer());
      case VendorSend.Refused refused -> commandHandler.fail(transfer.publicId(), refused.reason());
    }
  }

  // Why the transfer must not be sent, if it must not.
  private Optional<String> refusalOf(Transfer transfer) {
    var destination = transfer.destinationAddress();
    if (destination != null && !addressValidator.validate(transfer.asset(), destination).valid()) {
      return Optional.of(INVALID_DESTINATION.formatted(transfer.asset()));
    }
    if (transfer.purpose().returnsDeposit()) {
      return refusalOfReturn(transfer);
    }
    return Optional.empty();
  }

  // A return is sent only for a recorded deposit of its Asset, held for its Exchange (or none), for
  // no more than that deposit, and only when no other return of it has been sent or is in flight.
  private Optional<String> refusalOfReturn(Transfer transfer) {
    var transferId = Objects.requireNonNull(transfer.depositTransferId(), "a return names its deposit");
    var address = Objects.requireNonNull(transfer.depositAddress(), "a return names its deposit");
    var found = deposits.findByTransferIdAndAddress(transferId, address);
    if (found.isEmpty()) {
      return Optional.of(UNKNOWN_DEPOSIT.formatted(transferId, address));
    }
    var deposit = found.get();
    if (deposit.amount().asset() != transfer.asset()) {
      return Optional.of(DEPOSIT_OF_ANOTHER_ASSET.formatted(deposit.amount().asset(), transfer.asset()));
    }
    if (!Objects.equals(deposit.exchangeId(), transfer.exchangeId())) {
      return Optional.of(DEPOSIT_OF_ANOTHER_EXCHANGE);
    }
    if (transfer.amount().value().compareTo(deposit.amount().value()) > 0) {
      return Optional.of(MORE_THAN_THE_DEPOSIT.formatted(transfer.amount().value().toPlainString(),
        deposit.amount().value().toPlainString()));
    }
    // Requests about one deposit share its Kafka key, so they are checked one at a time. Should two
    // pass at once, holdDeposit lets only one be sent.
    return returnedAlready(transfer);
  }

  // The database lets one return at a time hold a deposit. A return refused the hold fails with
  // the return that holds it; when that one is not found (it failed since), the request is tried
  // again.
  private Optional<String> holdDeposit(Transfer transfer) {
    try {
      commandHandler.holdDeposit(transfer.publicId());
      return Optional.empty();
    } catch (DepositReturnedException e) {
      log.warn("Deposit held by another return transferId={} reference={}", transfer.publicId(),
        transfer.idempotencyReference());
      return Optional.of(returnedAlready(transfer).orElseThrow(() -> e));
    }
  }

  // Why the deposit must not be returned again, if another return of it was sent or is in flight.
  private Optional<String> returnedAlready(Transfer transfer) {
    var transferId = Objects.requireNonNull(transfer.depositTransferId(), "a return names its deposit");
    var address = Objects.requireNonNull(transfer.depositAddress(), "a return names its deposit");
    return transfers.findReturnsOf(transferId, address).stream()
      .filter(other -> !other.publicId().equals(transfer.publicId()))
      .filter(other -> other.getCurrentState() != Transfer.Status.SEND_FAILED)
      .findFirst()
      .map(other -> RETURNED_ALREADY.formatted(other.publicId()));
  }
}
