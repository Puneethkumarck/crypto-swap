package com.cryptoswap.exchange.domain.writeoff;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.WriteOffNotFoundException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WriteOffCommandHandler {

  private final WriteOffRepository writeOffs;
  private final OperatorActionRepository actions;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  @Transactional
  public WriteOff record(RecordWriteOff command) {
    var recorded = writeOffs.findByOrigin(command.origin());
    if (recorded.isPresent()) {
      log.info("Write-off already recorded for its origin publicId={} origin={} status={}",
        recorded.get().publicId(), command.origin(), recorded.get().getCurrentState());
      return recorded.get();
    }
    var saved = writeOffs.save(WriteOff.createNew(command, clock).writeOff());
    log.error("Write-off pending an operator's approval publicId={} exchangeId={} depositAddress={} amount={} "
      + "creditedAccount={} origin={}", saved.publicId(), saved.exchangeId(), saved.depositAddress(),
      saved.amount(), saved.creditedAccount(), saved.origin());
    return saved;
  }

  @Transactional
  public WriteOff approve(UUID publicId, WriteOffOrder order) {
    return carryOut(publicId, order, WriteOffAction.APPROVE, OperatorActionType.APPROVE_WRITE_OFF);
  }

  @Transactional
  public WriteOff reject(UUID publicId, WriteOffOrder order) {
    return carryOut(publicId, order, WriteOffAction.REJECT, OperatorActionType.REJECT_WRITE_OFF);
  }

  @Transactional
  public WriteOff retryPosting(UUID publicId, WriteOffOrder order) {
    return carryOut(publicId, order, WriteOffAction.RETRY, OperatorActionType.RETRY_WRITE_OFF_POSTING);
  }

  private WriteOff carryOut(UUID publicId, WriteOffOrder order, WriteOffAction expected,
    OperatorActionType actionType) {
    if (order.action() != expected) {
      throw new IllegalArgumentException("Expected a %s order, got %s".formatted(expected, order.action()));
    }
    var writeOff = writeOffs.getAndLock(publicId).orElseThrow(() -> WriteOffNotFoundException.of(publicId));
    if (writeOff.isReplayOf(order)) {
      log.info("Write-off order replayed publicId={} action={} key={} status={}", publicId, order.action(),
        order.idempotencyKey(), writeOff.getCurrentState());
      return writeOff;
    }
    var change = writeOff.ordered(order, clock);
    var saved = writeOffs.save(change.writeOff());
    publisher.publish(change.event());
    actions.save(OperatorAction.keyed(order.operator(), actionType,
      new OperatorActionSubject(SubjectType.WRITE_OFF, publicId.toString()), order.reason(),
      order.idempotencyKey(), clock));
    log.info("Write-off status changed publicId={} from={} to={} key={} reference={}", publicId,
      writeOff.getCurrentState(), saved.getCurrentState(), order.idempotencyKey(),
      saved.awaitedReference().orElse(null));
    return saved;
  }
}
