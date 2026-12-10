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
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.PostingRetryOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

  @Transactional
  public UnassignedDeposit retryPosting(UUID publicId, PostingRetryOrder order) {
    var deposit = deposits.getAndLock(publicId).orElseThrow(() -> UnassignedDepositNotFoundException.of(publicId));
    if (deposit.isReplayOf(order)) {
      log.info("Posting retry of an unassigned deposit replayed publicId={} key={} status={}", publicId,
        order.idempotencyKey(), deposit.getCurrentState());
      return deposit;
    }
    var change = deposit.postingRetried(order, clock);
    var saved = deposits.save(change.unassignedDeposit());
    publisher.publish(Objects.requireNonNull(change.event(), "A Posting retry publishes its request"));
    actions.save(OperatorAction.keyed(order.operator(), OperatorActionType.RETRY_UNASSIGNED_POSTING,
      new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT, publicId.toString()), order.reason(),
      order.idempotencyKey(), clock));
    log.info("Unassigned deposit status changed publicId={} from={} to={} key={} reference={}", publicId,
      deposit.getCurrentState(), saved.getCurrentState(), order.idempotencyKey(), saved.awaitedReference()
        .orElse(null));
    return saved;
  }
}
