package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositPostedHandler implements EventHandler<UnassignedDepositPosted> {

  private final UnassignedDepositRepository deposits;
  private final UnassignedDepositStateUpdater updater;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(UnassignedDepositPosted event) {
    var deposit = deposits.findByKey(UnassignedDeposit.keyOfReference(event.reference()))
      .filter(found -> found.depositAddress().equals(event.depositAddress()))
      .orElseThrow(() -> UnassignedDepositNotFoundException.ofReference(event.reference()));
    if (UnassignedDeposit.isFailedReturnFeeReference(event.reference())) {
      settleFailedReturnFee(deposit, event);
      return;
    }
    var from = deposit.getCurrentState();
    var steps = deposit.postedSteps(event.outcome(), clock);
    if (steps.isEmpty() || !deposit.awaitedReference().map(event.reference()::equals).orElse(false)) {
      log.info("Posting result the unassigned deposit no longer waits on ignored publicId={} reference={} status={}",
        deposit.publicId(), event.reference(), from);
      return;
    }
    var results = updater.apply(deposit, steps);
    var changed = results.getLast().unassignedDeposit();
    deposits.save(changed);
    results.forEach(result -> publisher.publish(result.event()));
    if (event.outcome() == PostingOutcome.REFUSED) {
      log.error("ledger-service refused an unassigned deposit's Posting, it waits for an operator publicId={} "
        + "reference={}", deposit.publicId(), event.reference());
    }
    log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(), from,
      changed.getCurrentState());
  }

  private void settleFailedReturnFee(UnassignedDeposit deposit, UnassignedDepositPosted event) {
    if (event.outcome() == PostingOutcome.REFUSED) {
      log.error("ledger-service refused the network fee Posting of an unassigned deposit's failed return, it waits "
        + "for an operator publicId={} reference={}", deposit.publicId(), event.reference());
      return;
    }
    log.info("Network fee of an unassigned deposit's failed return posted publicId={} reference={}",
      deposit.publicId(), event.reference());
  }
}
