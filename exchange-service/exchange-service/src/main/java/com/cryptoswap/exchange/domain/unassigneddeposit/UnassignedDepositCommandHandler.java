package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Requests the return of an unassigned deposit in one transaction (ADR-0026): the deposit is locked, the replay and
// its status are checked again under the lock, the return is applied and saved, the transfer request is written to
// the outbox, and the operator action is recorded. So two returns at once run one after the other, and the second
// meets a deposit it cannot return. Log lines name the deposit, never the operator.
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositCommandHandler {

  private final UnassignedDepositRepository deposits;
  private final OperatorActionRepository actions;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  @Transactional
  public UnassignedDeposit requestReturn(UUID publicId, ReturnOrder order, @Nullable CryptoAmount feeEstimate) {
    var deposit = deposits.getAndLock(publicId).orElseThrow(() -> UnassignedDepositNotFoundException.of(publicId));
    if (deposit.isReplayOf(order)) {
      log.info("Return of an unassigned deposit replayed publicId={} status={}", publicId,
        deposit.getCurrentState());
      return deposit;
    }
    var change = deposit.returnRequested(order, feeEstimate, clock);
    var saved = deposits.save(change.unassignedDeposit());
    publisher.publish(change.event());
    actions.save(OperatorAction.record(order.operator(), OperatorActionType.RETURN_UNASSIGNED_DEPOSIT,
      new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT, publicId.toString()), order.reason(), clock));
    log.info("Unassigned deposit status changed publicId={} from={} to={} reference={}", publicId,
      deposit.getCurrentState(), saved.getCurrentState(), saved.returnReference());
    return saved;
  }
}
