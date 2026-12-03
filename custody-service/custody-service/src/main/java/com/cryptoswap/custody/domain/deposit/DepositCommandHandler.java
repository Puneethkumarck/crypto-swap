package com.cryptoswap.custody.domain.deposit;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.model.DepositChangeResult;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Records the deposits of a transfer the vendor's API reported and publishes a notification for
// each one first seen or gained confirmations, or, when the vendor reports the transfer removed,
// failed or replaced, drops each deposit of it and publishes that (#76), in one transaction with
// the records (ADR-0014). Every delivery takes the pool lock of each Asset it may touch before it
// reads a deposit, so two deliveries of the same transfer run one after the other and the second
// sees the first's records (ADR-0011): a live report credits only its own Assets, a drop names
// none and locks every pool. READ_COMMITTED: once the lock is held, a lookup sees what a
// concurrent delivery committed. A drop that runs first finds nothing to drop; a live report the
// vendor answered before the drop and that runs after it then records the deposit as seen.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositCommandHandler {

  private final DepositRepository deposits;
  private final DepositAddressRepository depositAddresses;
  private final EventPublisher<DepositNotified> notifiedPublisher;
  private final EventPublisher<DepositDropped> droppedPublisher;
  private final Clock clock;

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<StateChangedEvent> record(IncomingTransfer transfer) {
    if (transfer.isDropped()) {
      return drop(transfer);
    }
    if (!transfer.isDeposit()) {
      log.info("Transfer is not a deposit into our wallet transferId={} incoming={} state={} credits={}",
        transfer.transferId(), transfer.incoming(), transfer.state(), transfer.credits().size());
      return List.of();
    }
    lockPools(transfer.credits().stream().map(credit -> credit.amount().asset()).toList());
    var published = new ArrayList<StateChangedEvent>();
    for (var credit : transfer.credits()) {
      changed(transfer, credit).ifPresent(change -> published.add(save(change)));
    }
    return List.copyOf(published);
  }

  // Drops each deposit of the transfer not dropped yet. The transfer lists no credits once dropped,
  // so it names no Asset: every pool is locked, in the order record() locks them, before its
  // deposits are found by its ID. Drops are rare, so the wider lock costs little.
  private List<StateChangedEvent> drop(IncomingTransfer transfer) {
    lockPools(List.of(Asset.values()));
    var known = deposits.findByTransferId(transfer.transferId());
    if (known.isEmpty()) {
      log.info("Dropped transfer was never a deposit transferId={} state={}", transfer.transferId(),
        transfer.vendorState());
      return List.of();
    }
    var published = new ArrayList<StateChangedEvent>();
    for (var deposit : known) {
      if (deposit.isDropped()) {
        log.info("Deposit already dropped transferId={} address={}", deposit.transferId(), deposit.address());
        continue;
      }
      log.warn("Deposit dropped by the vendor transferId={} address={} exchangeId={} confirmations={} state={}",
        deposit.transferId(), deposit.address(), deposit.exchangeId(), deposit.confirmations(),
        transfer.vendorState());
      published.add(save(deposit.drop(transfer, clock)));
    }
    return List.copyOf(published);
  }

  private void lockPools(Collection<Asset> assets) {
    assets.stream().distinct().sorted(Comparator.naturalOrder()).forEach(depositAddresses::lockPool);
  }

  private StateChangedEvent save(DepositChangeResult change) {
    deposits.save(change.deposit());
    return switch (change.event()) {
      case DepositNotified notified -> {
        notifiedPublisher.publish(notified);
        yield notified;
      }
      case DepositDropped dropped -> {
        droppedPublisher.publish(dropped);
        yield dropped;
      }
      case null, default -> throw new IllegalStateException("A deposit change publishes " + change.event());
    };
  }

  private Optional<DepositChangeResult> changed(IncomingTransfer transfer, Credit credit) {
    var known = deposits.findByTransferIdAndAddress(transfer.transferId(), credit.address());
    if (known.isEmpty()) {
      var slot = depositAddresses.findByAddress(credit.address());
      var exchangeId = slot.map(DepositAddress::exchangeId).orElse(null);
      // The pool's spelling of an address it holds, so one address is always one key.
      var address = slot.map(DepositAddress::address).orElse(credit.address());
      log.info("Deposit seen transferId={} address={} exchangeId={} asset={} confirmations={}",
        transfer.transferId(), address, exchangeId, credit.amount().asset(), transfer.confirmations());
      return Optional.of(Deposit.createNew(transfer, new Credit(address, credit.amount()), exchangeId, clock));
    }
    if (known.get().isDropped()) {
      log.error("A dropped deposit is reported live again; nothing is published, an operator must look at it "
        + "transferId={} address={} exchangeId={} confirmations={}", transfer.transferId(), credit.address(),
        known.get().exchangeId(), transfer.confirmations());
      return Optional.empty();
    }
    var further = known.get().confirmedFurther(transfer, credit, clock);
    if (further.isPresent()) {
      log.info("Deposit gained confirmations transferId={} address={} exchangeId={} confirmations={}",
        transfer.transferId(), credit.address(), known.get().exchangeId(), transfer.confirmations());
    } else {
      log.info("Deposit already notified transferId={} address={} confirmations={} reported={}",
        transfer.transferId(), credit.address(), known.get().confirmations(), transfer.confirmations());
    }
    return further;
  }
}
