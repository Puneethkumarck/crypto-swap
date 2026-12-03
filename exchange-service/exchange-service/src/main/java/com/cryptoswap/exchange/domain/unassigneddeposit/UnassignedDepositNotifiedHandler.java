package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositNotified;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Keeps every deposit custody-service saw at an address no Exchange held (#44). The first notification creates it
// with the confirmations its Asset needs now; each one after raises its confirmations; once they are reached it is
// confirmed and its Posting is requested, in the same transaction. A confirmed or dropped deposit is left alone, so
// a redelivery changes nothing. Two first notifications at once meet the deposit's unique key, and the one that
// lost is delivered again (ConcurrentChangeException is retryable).
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositNotifiedHandler implements EventHandler<UnassignedDepositNotified> {

  private final UnassignedDepositRepository deposits;
  private final UnassignedDepositStateUpdater updater;
  private final EventPublisher<StateChangedEvent> publisher;
  private final RequiredConfirmations requiredConfirmations;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(UnassignedDepositNotified event) {
    var seen = event.deposit();
    var key = UnassignedDeposit.keyOf(seen.transferId(), event.depositAddress());
    var existing = deposits.findByKey(key);
    var results = new ArrayList<UnassignedDepositChangeResult>();
    UnassignedDeposit deposit;
    if (existing.isPresent()) {
      deposit = existing.get();
    } else {
      var created = UnassignedDeposit.createNew(event.depositAddress(), seen,
        requiredConfirmations.of(seen.amount().asset()), clock);
      results.add(created);
      deposit = created.unassignedDeposit();
      log.info("Unassigned deposit kept publicId={} key={} transferId={} amount={}", deposit.publicId(), key,
        seen.transferId(), seen.amount());
    }
    var steps = deposit.depositSteps(seen, clock);
    if (steps.isEmpty() && existing.isPresent()) {
      log.info("Unassigned deposit report changed nothing publicId={} status={} confirmations={}",
        deposit.publicId(), deposit.getCurrentState(), seen.confirmations());
      return;
    }
    results.addAll(updater.apply(deposit, steps));
    var last = results.getLast().unassignedDeposit();
    deposits.save(last);
    results.forEach(result -> publisher.publish(result.event()));
    if (last.getCurrentState() != deposit.getCurrentState()) {
      log.info("Unassigned deposit status changed publicId={} from={} to={}", last.publicId(),
        deposit.getCurrentState(), last.getCurrentState());
    }
  }
}
