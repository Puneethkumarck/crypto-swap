package com.cryptoswap.custody.domain.deposit;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Records the deposits of a transfer the vendor's API reported and publishes a notification for
// each one first seen or gained confirmations, in one transaction with the records (ADR-0014).
// The pool lock of each credited Asset makes two deliveries of the same transfer run one after
// the other, so the second sees the first's records and publishes nothing (ADR-0011).
// READ_COMMITTED: once the lock is held, a lookup sees what a concurrent delivery committed.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositCommandHandler {

  private final DepositRepository deposits;
  private final DepositAddressRepository depositAddresses;
  private final EventPublisher<DepositNotified> publisher;
  private final Clock clock;

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<DepositNotified> record(IncomingTransfer transfer) {
    if (!transfer.isDeposit()) {
      log.info("Transfer is not a deposit into our wallet transferId={} incoming={} live={} credits={}",
        transfer.transferId(), transfer.incoming(), transfer.live(), transfer.credits().size());
      return List.of();
    }
    transfer.credits().stream()
      .map(credit -> credit.amount().asset())
      .distinct()
      .sorted(Comparator.naturalOrder())
      .forEach(depositAddresses::lockPool);
    var notified = new ArrayList<DepositNotified>();
    for (var credit : transfer.credits()) {
      changed(transfer, credit).ifPresent(deposit -> {
        var event = deposits.save(deposit).notified();
        publisher.publish(event);
        notified.add(event);
      });
    }
    return List.copyOf(notified);
  }

  private Optional<Deposit> changed(IncomingTransfer transfer, Credit credit) {
    var known = deposits.findByTransferIdAndAddress(transfer.transferId(), credit.address());
    if (known.isEmpty()) {
      var slot = depositAddresses.findByAddress(credit.address());
      var exchangeId = slot.map(DepositAddress::exchangeId).orElse(null);
      // The pool's spelling of an address it holds, so one address is always one key.
      var address = slot.map(DepositAddress::address).orElse(credit.address());
      log.info("Deposit seen transferId={} address={} exchangeId={} asset={} confirmations={}",
        transfer.transferId(), address, exchangeId, credit.amount().asset(), transfer.confirmations());
      return Optional.of(Deposit.firstSeen(transfer, new Credit(address, credit.amount()), exchangeId, clock));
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
