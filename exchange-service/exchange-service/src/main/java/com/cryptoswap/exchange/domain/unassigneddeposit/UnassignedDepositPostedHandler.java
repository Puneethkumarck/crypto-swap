package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Applies ledger-service's result for an unassigned deposit's Posting: the deposit's, or its return's. The
// reference names the deposit by its key; a result for a reference the deposit no longer waits on, a redelivery, is
// ignored. A refused Posting is logged at ERROR, and the deposit waits for an operator. A key no deposit has is bad
// data, dead-lettered at once.
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositPostedHandler implements EventHandler<UnassignedDepositPosted> {

  private final UnassignedDepositRepository deposits;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(UnassignedDepositPosted event) {
    var deposit = deposits.findByKey(UnassignedDeposit.keyOfReference(event.reference()))
      .filter(found -> found.depositAddress().equals(event.depositAddress()))
      .orElseThrow(() -> UnassignedDepositNotFoundException.ofReference(event.reference()));
    var from = deposit.getCurrentState();
    var waitsOnAPosting = from == UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED
      || from == UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED;
    if (!waitsOnAPosting || !deposit.awaitedReference().map(event.reference()::equals).orElse(false)) {
      log.info("Posting result the unassigned deposit no longer waits on ignored publicId={} reference={} status={}",
        deposit.publicId(), event.reference(), deposit.getCurrentState());
      return;
    }
    var changed = from == UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED
      ? deposit.depositPosted(event.outcome(), clock).unassignedDeposit()
      : deposit.returnPosted(event.outcome(), clock).unassignedDeposit();
    deposits.save(changed);
    if (event.outcome() == PostingOutcome.REFUSED) {
      log.error("ledger-service refused an unassigned deposit's Posting, it waits for an operator publicId={} "
        + "reference={}", deposit.publicId(), event.reference());
    }
    log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(), from,
      changed.getCurrentState());
  }
}
