package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositReturnSettledHandler implements EventHandler<UnassignedDepositReturnSettled> {

  private final UnassignedDepositRepository deposits;
  private final UnassignedDepositStateUpdater updater;
  private final EventPublisher<StateChangedEvent> publisher;
  private final WriteOffCommandHandler writeOffs;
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
      steps = deposit.returnFailedSteps(event.transactionHash(), reason, fee, clock);
    }
    var results = updater.apply(deposit, steps);
    var last = results.getLast().unassignedDeposit();
    deposits.save(last);
    results.forEach(result -> publisher.publish(result.event()));
    log.info("Unassigned deposit status changed publicId={} from={} to={}", deposit.publicId(),
      deposit.getCurrentState(), last.getCurrentState());
    last.dropLoss().ifPresent(loss -> {
      var writeOff = writeOffs.record(loss);
      log.error("Unassigned deposit returned after its transfer was dropped; its loss waits for an operator's "
        + "approval publicId={} writeOffId={}", deposit.publicId(), writeOff.publicId());
    });
  }
}
