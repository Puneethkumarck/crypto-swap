package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Applies custody-service's result for the return of an unassigned deposit. A completed return keeps its hash and
// fee and requests its Posting, in the same transaction; one with no fee reported is logged at WARN, as its Posting
// records no fee. A failed return keeps its reason, and an operator may send it again; a fee it paid is not
// recorded in the Ledger (design.md, Non-Goals), so it is logged at ERROR. A result for a reference the deposit no
// longer waits on, a redelivery, is ignored; a key no deposit has is bad data, dead-lettered at once.
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositReturnSettledHandler implements EventHandler<UnassignedDepositReturnSettled> {

  private final UnassignedDepositRepository deposits;
  private final UnassignedDepositStateUpdater updater;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(UnassignedDepositReturnSettled event) {
    var deposit = deposits.findByKey(UnassignedDeposit.keyOfReference(event.reference()))
      .orElseThrow(() -> UnassignedDepositNotFoundException.ofReference(event.reference()));
    if (deposit.getCurrentState() != UnassignedDeposit.Status.RETURN_TRIGGERED
      || !deposit.returnReference().equals(event.reference())) {
      log.info("Transfer result the unassigned deposit no longer waits on ignored publicId={} reference={} status={}",
        deposit.publicId(), event.reference(), deposit.getCurrentState());
      return;
    }
    var fee = event.networkFee();
    List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> steps;
    if (event.completed()) {
      var hash = Objects.requireNonNull(event.transactionHash(), "transactionHash");
      steps = List.of(found -> found.returnCompleted(hash, fee, clock), found -> found.returnPostingTriggered(clock));
      if (fee == null || fee.value().signum() == 0) {
        log.warn("Unassigned deposit returned with no network fee reported, its Posting records none publicId={} "
          + "reference={}", deposit.publicId(), event.reference());
      }
    } else {
      var reason = Objects.requireNonNull(event.failureReason(), "failureReason");
      steps = List.of(found -> found.returnFailed(event.transactionHash(), reason, fee, clock));
      if (fee != null && fee.value().signum() > 0) {
        log.error("Failed return of an unassigned deposit paid a network fee the Ledger does not record publicId={} "
          + "reference={} networkFee={}", deposit.publicId(), event.reference(), fee);
      }
    }
    var results = updater.apply(deposit, steps);
    var last = results.getLast().unassignedDeposit();
    deposits.save(last);
    results.forEach(result -> publisher.publish(result.event()));
    log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(),
      deposit.getCurrentState(), last.getCurrentState());
  }
}
