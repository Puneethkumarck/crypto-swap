package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Drops an unassigned deposit custody-service reports dropped (#76) while it is still confirming. A drop that
// arrives before its deposit keeps the deposit as dropped, so the notification that follows changes nothing. A drop
// once the deposit is confirmed changes nothing and is logged at ERROR for an operator, as for an Exchange.
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositDroppedHandler implements EventHandler<UnassignedDepositDropped> {

  private final UnassignedDepositRepository deposits;
  private final RequiredConfirmations requiredConfirmations;
  private final UnassignedDepositStateUpdater updater;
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
    switch (deposit.getCurrentState()) {
      case CONFIRMING -> {
        deposits.save(deposit.dropped(clock).unassignedDeposit());
        log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(),
          UnassignedDeposit.Status.CONFIRMING, UnassignedDeposit.Status.DROPPED);
      }
      case DROPPED -> log.info("Unassigned deposit already dropped publicId={}", deposit.publicId());
      default -> {
        if (deposit.droppedAt() != null) {
          log.info("Unassigned deposit drop already kept publicId={}", deposit.publicId());
          return;
        }
        deposits.save(deposit.droppedAfterConfirmations(clock).unassignedDeposit());
        log.error("Unassigned deposit dropped after its confirmations, it cannot be returned and waits for an "
          + "operator publicId={} transferId={} status={}", deposit.publicId(), deposit.transferId(),
          deposit.getCurrentState());
      }
    }
  }
}
