package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositDroppedHandler implements EventHandler<UnassignedDepositDropped> {

  private final UnassignedDepositRepository deposits;
  private final RequiredConfirmations requiredConfirmations;
  private final UnassignedDepositStateUpdater updater;
  private final EventPublisher<StateChangedEvent> publisher;
  private final WriteOffCommandHandler writeOffs;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(UnassignedDepositDropped event) {
    var seen = event.deposit();
    var key = UnassignedDeposit.keyOf(seen.transferId(), event.depositAddress());
    var existing = deposits.findByKey(key);
    if (existing.isEmpty()) {
      var created = UnassignedDeposit.createNew(event.depositAddress(), seen,
        requiredConfirmations.of(seen.amount().asset()), clock).unassignedDeposit();
      var dropped = updater.apply(created, List.of(deposit -> deposit.dropped(clock))).getLast().unassignedDeposit();
      deposits.save(dropped);
      log.info("Unassigned deposit dropped before it was notified publicId={} key={} transferId={}",
        dropped.publicId(), key, seen.transferId());
      return;
    }
    var deposit = existing.get();
    var steps = deposit.dropSteps(clock);
    if (steps.isEmpty()) {
      log.info("Unassigned deposit drop already kept publicId={} status={}", deposit.publicId(),
        deposit.getCurrentState());
      return;
    }
    var results = updater.apply(deposit, steps);
    var last = results.getLast().unassignedDeposit();
    deposits.save(last);
    results.stream().map(UnassignedDepositChangeResult::event).filter(Objects::nonNull).forEach(publisher::publish);
    var loss = last.dropLoss();
    if (loss.isPresent()) {
      var writeOff = writeOffs.record(loss.get());
      log.error("Unassigned deposit dropped after its return was sent; its loss waits for an operator's approval "
        + "publicId={} transferId={} status={} writeOffId={}", deposit.publicId(), deposit.transferId(),
        deposit.getCurrentState(), writeOff.publicId());
      return;
    }
    switch (last.getCurrentState()) {
      case DROPPED -> log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(),
        deposit.getCurrentState(), last.getCurrentState());
      case DROP_POSTING_TRIGGERED -> log.info("Unassigned deposit dropped after its Posting, its Posting is reversed "
        + "publicId={} transferId={}", deposit.publicId(), deposit.transferId());
      case DEPOSIT_POSTING_TRIGGERED, RETURN_FEE_POSTING_TRIGGERED ->
        log.info("Unassigned deposit dropped while its Posting is in flight, it is "
          + "reversed once posted publicId={} transferId={}", deposit.publicId(), deposit.transferId());
      case RETURN_TRIGGERED, RETURN_FEE_POSTING_FAILED -> log.info("Unassigned deposit dropped while its return or "
        + "fee Posting is under way, it is reversed once that settles publicId={} transferId={} status={}",
        deposit.publicId(), deposit.transferId(), deposit.getCurrentState());
      default -> log.error("Unassigned deposit dropped after its confirmations, it cannot be returned and waits for an "
        + "operator publicId={} transferId={} status={}", deposit.publicId(), deposit.transferId(),
        deposit.getCurrentState());
    }
  }
}
