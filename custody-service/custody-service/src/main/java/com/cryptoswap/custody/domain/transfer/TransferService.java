package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.EventHandler;
import com.cryptoswap.custody.domain.address.AddressValidator;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.SendNotTakenException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransferService implements EventHandler<RequestTransfer> {

  static final String INVALID_DESTINATION = "The destination address is not valid for %s";
  static final String UNKNOWN_DEPOSIT = "No deposit %s to %s is recorded";
  static final String DEPOSIT_OF_ANOTHER_ASSET = "The deposit is in %s, not %s";
  static final String DEPOSIT_OF_ANOTHER_EXCHANGE = "The deposit was not made to this Exchange's Deposit Address";
  static final String DROPPED_DEPOSIT = "The deposit was dropped from the chain";
  static final String UNCONFIRMED_DEPOSIT = "The deposit has %d of the %d confirmations %s requires";
  static final String MORE_THAN_THE_DEPOSIT = "The amount %s is more than the deposit of %s";
  static final String RETURNED_ALREADY = "The deposit is returned by transfer %s";
  static final String REFUSED_AFTER_AN_ATTEMPT = "the vendor refused a send an earlier attempt may have made: %s";
  static final String NOT_SENT_AGAIN = "an earlier attempt may have sent it, and it may not be sent again: %s";
  static final String AWAITING_APPROVAL = "the send awaits approval %s and is not sent again";

  private final TransferCommandHandler commandHandler;
  private final Wallet wallet;
  private final AddressValidator addressValidator;
  private final DepositRepository deposits;
  private final TransferRepository transfers;
  private final ConfirmationThresholds thresholds;

  @Override
  public void handle(RequestTransfer request) {
    var recorded = commandHandler.record(request);
    if (recorded.isAccepted()) {
      lookUpAccepted(recorded);
      return;
    }
    if (!recorded.awaitsSend()) {
      return;
    }
    var attemptedEarlier = recorded.sendAttempted();
    try (var claim = new HeldClaim(recorded)) {
      if (attemptedEarlier) {
        var earlier = wallet.findSent(recorded.order());
        if (earlier.isPresent()) {
          log.info("Transfer found at the vendor under its dedupe key transferId={}", recorded.publicId());
          settle(claim, earlier.get(), false);
          return;
        }
        if (recorded.awaitingApproval()) {
          throw TransferUnconfirmedException.of(recorded.order().dedupeKey(),
            AWAITING_APPROVAL.formatted(recorded.pendingApprovalId()));
        }
      }
      var refusal = refusalOf(recorded);
      if (refusal.isEmpty() && recorded.purpose().returnsDeposit()) {
        refusal = holdDeposit(claim);
      }
      if (refusal.isPresent()) {
        if (attemptedEarlier) {
          log.warn("Transfer refused here after an earlier send attempt; left in flight transferId={} reason={}",
            recorded.publicId(), refusal.get());
          throw TransferUnconfirmedException.of(recorded.order().dedupeKey(), NOT_SENT_AGAIN.formatted(refusal.get()));
        }
        commandHandler.fail(claim.transfer(), refusal.get());
        claim.settled();
        return;
      }
      claim.update(commandHandler.recordSendAttempt(claim.transfer()));
      VendorSend answer;
      try {
        answer = wallet.send(recorded.order());
      } catch (SendNotTakenException e) {
        claim.sendNotTaken(!attemptedEarlier);
        throw e;
      }
      settle(claim, answer, !attemptedEarlier);
    }
  }

  private void lookUpAccepted(Transfer accepted) {
    var found = wallet.findSent(accepted.order());
    if (found.isPresent() && found.get() instanceof VendorSend.Sent sent) {
      commandHandler.report(accepted.publicId(), sent.transfer().vendorTransferId(),
        sent.transfer().transactionHash(), sent);
      return;
    }
    log.warn("Transfer accepted by the vendor not found sent under its dedupe key; left for its webhook "
      + "transferId={} reference={} found={}", accepted.publicId(), accepted.idempotencyReference(),
      found.map(answer -> answer.getClass().getSimpleName()).orElse("nothing"));
  }

  private void settle(HeldClaim claim, VendorSend answer, boolean firstAttempt) {
    var transfer = claim.transfer();
    var dedupeKey = transfer.order().dedupeKey();
    switch (answer) {
      case VendorSend.Sent sent -> commandHandler.accept(transfer, sent.transfer());
      case VendorSend.Refused refused -> commandHandler.fail(transfer, refused.reason());
      case VendorSend.MovedNoCoins dead -> commandHandler.fail(transfer, dead.reason());
      case VendorSend.ReplacedUnresolved replaced -> throw TransferUnconfirmedException.of(dedupeKey,
        replaced.reason());
      case VendorSend.RefusedUnderItsKey refused -> {
        if (!firstAttempt) {
          throw TransferUnconfirmedException.of(dedupeKey, REFUSED_AFTER_AN_ATTEMPT.formatted(refused.reason()));
        }
        commandHandler.fail(transfer, refused.reason());
      }
      case VendorSend.AwaitingApproval awaiting -> {
        claim.update(commandHandler.recordAwaitingApproval(transfer, awaiting.approvalId()));
        throw TransferUnconfirmedException.of(dedupeKey, AWAITING_APPROVAL.formatted(awaiting.approvalId()));
      }
    }
    claim.settled();
  }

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
    if (deposit.isDropped()) {
      return Optional.of(DROPPED_DEPOSIT);
    }
    var required = deposit.requiredConfirmationsOr(thresholds.requiredFor(deposit.amount().asset()));
    if (deposit.confirmations() < required) {
      return Optional.of(UNCONFIRMED_DEPOSIT.formatted(deposit.confirmations(), required, deposit.amount().asset()));
    }
    if (transfer.amount().value().compareTo(deposit.amount().value()) > 0) {
      return Optional.of(MORE_THAN_THE_DEPOSIT.formatted(transfer.amount().value().toPlainString(),
        deposit.amount().value().toPlainString()));
    }
    return returnedAlready(transfer);
  }

  private Optional<String> holdDeposit(HeldClaim claim) {
    var transfer = claim.transfer();
    try {
      claim.update(commandHandler.holdDeposit(transfer));
      return Optional.empty();
    } catch (DepositReturnedException e) {
      log.warn("Deposit held by another return transferId={} reference={}", transfer.publicId(),
        transfer.idempotencyReference());
      return Optional.of(returnedAlready(transfer).orElseThrow(() -> e));
    }
  }

  private Optional<String> returnedAlready(Transfer transfer) {
    var transferId = Objects.requireNonNull(transfer.depositTransferId(), "a return names its deposit");
    var address = Objects.requireNonNull(transfer.depositAddress(), "a return names its deposit");
    return transfers.findReturnsOf(transferId, address).stream()
      .filter(other -> !other.publicId().equals(transfer.publicId()))
      .filter(other -> !other.isFailed())
      .findFirst()
      .map(other -> RETURNED_ALREADY.formatted(other.publicId()));
  }

  private final class HeldClaim implements AutoCloseable {

    private Transfer transfer;
    private boolean settled;
    private boolean forgetSendAttempt;

    private HeldClaim(Transfer transfer) {
      this.transfer = transfer;
    }

    Transfer transfer() {
      return transfer;
    }

    void update(Transfer saved) {
      transfer = saved;
    }

    void settled() {
      settled = true;
    }

    void sendNotTaken(boolean noEarlierAttempt) {
      forgetSendAttempt = noEarlierAttempt;
    }

    @Override
    public void close() {
      if (settled) {
        return;
      }
      log.warn("Transfer left in flight, to be tried again transferId={} reference={} sendAttempted={}",
        transfer.publicId(), transfer.idempotencyReference(), transfer.sendAttempted());
      commandHandler.unclaim(transfer, forgetSendAttempt);
    }
  }
}
