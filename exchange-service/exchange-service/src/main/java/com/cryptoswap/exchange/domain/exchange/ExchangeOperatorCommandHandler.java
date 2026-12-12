package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeOperatorCommandHandler {

  private final ExchangeRepository exchanges;
  private final OperatorActionRepository actions;
  private final EventPublisher<StateChangedEvent> publisher;
  private final ExchangeStateUpdater stateUpdater;
  private final Clock clock;

  @Transactional
  public Exchange setRefundAddress(UUID exchangeId, RefundAddressOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.refundAddressSetWith(order)) {
      log.info("Operator's Refund Address replayed exchangeId={}", exchangeId);
      return exchange;
    }
    var change = exchange.setRefundAddress(order);
    var saved = exchanges.save(change.exchange());
    var event = change.event();
    if (event != null) {
      publisher.publish(event);
    }
    exchange.extraDepositsToldOfRefundAddress(saved).forEach(publisher::publish);
    actions.save(OperatorAction.record(operator, OperatorActionType.SET_REFUND_ADDRESS,
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), clock));
    log.info("Operator's Refund Address set exchangeId={} stage={} refundRequested={}", exchangeId,
      saved.getCurrentState(), event != null);
    return saved;
  }

  @Transactional
  public Exchange decideReview(UUID exchangeId, ReviewOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.reviewDecidedWith(order)) {
      log.info("Review decision replayed exchangeId={} outcome={}", exchangeId, order.outcome());
      return exchange;
    }
    var change = exchange.decideReview(order, clock);
    var saved = exchanges.save(change.exchange());
    var event = change.event();
    if (event != null) {
      publisher.publish(event);
    }
    actions.save(OperatorAction.record(operator, actionOf(order.outcome()),
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), clock));
    log.info("Review decided exchangeId={} outcome={} stage={}", exchangeId, order.outcome(),
      saved.getCurrentState());
    return saved;
  }

  @Transactional
  public Exchange orderRecovery(UUID exchangeId, RecoveryOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.recoveryOrderedWith(order)) {
      log.info("Recovery order replayed exchangeId={} action={}", exchangeId, order.action());
      return exchange;
    }
    var change = exchange.orderRecovery(order, clock);
    var saved = exchanges.save(change.exchange());
    var event = change.event();
    if (event != null) {
      publisher.publish(event);
    }
    actions.save(OperatorAction.keyed(operator, actionOf(order.action()),
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), order.idempotencyKey(),
      clock));
    log.info("Recovery ordered exchangeId={} action={} stage={}", exchangeId, order.action(),
      saved.getCurrentState());
    return saved;
  }

  @Transactional
  public Exchange decideHeldRefundAddress(UUID exchangeId, HeldRefundAddressOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.heldRefundAddressDecidedWith(order)) {
      log.info("Decision on a held Refund Address replayed exchangeId={} outcome={}", exchangeId, order.outcome());
      return exchange;
    }
    var change = exchange.decideHeldRefundAddress(order);
    var saved = exchanges.save(change.exchange());
    var event = change.event();
    if (event != null) {
      publisher.publish(event);
    }
    exchange.extraDepositsToldOfRefundAddress(saved).forEach(publisher::publish);
    actions.save(OperatorAction.keyed(operator, actionOf(order.outcome()),
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), order.idempotencyKey(),
      clock));
    log.info("Held Refund Address decided exchangeId={} outcome={} stage={}", exchangeId, order.outcome(),
      saved.getCurrentState());
    return saved;
  }

  @Transactional
  public Exchange orderExtraDeposit(UUID exchangeId, UUID depositId, ExtraDepositOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var record = exchange.extraDepositById(depositId)
      .orElseThrow(() -> ExtraDepositNotFoundException.of(exchangeId, depositId));
    if (record.isReplayOf(order)) {
      log.info("Extra deposit order replayed exchangeId={} depositId={} kind={}", exchangeId, depositId,
        order.kind());
      return exchange;
    }
    if (exchange.usesExtraDepositKey(order.idempotencyKey())) {
      throw IdempotencyException.extraDepositKeyReused(order.idempotencyKey());
    }
    var change = exchange.orderExtraDeposit(depositId, order, clock);
    var ordered = change.exchange();
    var carriedOut = stateUpdater.apply(ordered, ordered.closedExtraDepositDueSteps(depositId, clock));
    var saved = exchanges.save(carriedOut.isEmpty() ? ordered : carriedOut.getLast().exchange());
    var event = change.event();
    if (event != null) {
      publisher.publish(event);
    }
    carriedOut.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).forEach(publisher::publish);
    actions.save(OperatorAction.keyed(operator, actionOf(order.kind()),
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()),
      "extra deposit %s: %s".formatted(depositId, order.reason()), order.idempotencyKey(), clock));
    log.info("Extra deposit order recorded exchangeId={} depositId={} kind={}", exchangeId, depositId, order.kind());
    return saved;
  }

  @Transactional
  public Exchange reviewCooldownDeposit(UUID exchangeId, String transferId, CooldownReviewAction action,
    UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var record = exchange.cooldownDepositOf(transferId)
      .orElseThrow(() -> ExtraDepositNotFoundException.ofTransfer(exchangeId, transferId));
    if (record.isReplayOf(action)) {
      log.info("Cooldown deposit review replayed exchangeId={} depositId={} kind={}", exchangeId, record.publicId(),
        action.kind());
      return exchange;
    }
    if (exchange.usesExtraDepositKey(action.idempotencyKey())) {
      throw IdempotencyException.extraDepositKeyReused(action.idempotencyKey());
    }
    if (action.isDecision() && !record.admitsDecision(action.kind())) {
      log.warn("Cooldown deposit moved since its review decision was recorded exchangeId={} depositId={} status={}",
        exchangeId, record.publicId(), record.getCurrentState());
      throw ConcurrentChangeException.ofCooldownDepositReview(record.publicId());
    }
    var changes = stateUpdater.apply(exchange, exchange.reviewCooldownDepositSteps(transferId, action, clock));
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> {
      var event = change.event();
      if (event != null) {
        publisher.publish(event);
      }
    });
    actions.save(OperatorAction.keyed(operator, actionOf(action.kind()),
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()),
      "extra deposit %s: %s".formatted(record.publicId(), action.reason()), action.idempotencyKey(), clock));
    log.info("Cooldown deposit reviewed exchangeId={} depositId={} kind={} rescreened={} status={}", exchangeId,
      record.publicId(), action.kind(), action.rescreened(),
      saved.requireExtraDeposit(transferId).getCurrentState());
    return saved;
  }

  private static OperatorActionType actionOf(CooldownReviewAction.Kind kind) {
    return switch (kind) {
      case REFUND -> OperatorActionType.REFUND_COOLDOWN_DEPOSIT;
      case KEEP -> OperatorActionType.KEEP_COOLDOWN_DEPOSIT;
      case RESCREEN -> OperatorActionType.RESCREEN_COOLDOWN_DEPOSIT;
      case REPORT -> OperatorActionType.RECORD_COOLDOWN_DEPOSIT_REPORT;
    };
  }

  private static OperatorActionType actionOf(ExtraDepositOrderKind kind) {
    return switch (kind) {
      case RETURN -> OperatorActionType.RETURN_EXTRA_DEPOSIT;
      case CLOSE -> OperatorActionType.CLOSE_EXTRA_DEPOSIT;
      case RETRY -> OperatorActionType.RETRY_EXTRA_DEPOSIT_STEP;
    };
  }

  private static OperatorActionType actionOf(HeldRefundAddressOutcome outcome) {
    return switch (outcome) {
      case RELEASE -> OperatorActionType.RELEASE_HELD_REFUND_ADDRESS;
      case REFUSE -> OperatorActionType.REFUSE_HELD_REFUND_ADDRESS;
    };
  }

  private static OperatorActionType actionOf(RecoveryAction action) {
    return switch (action) {
      case RETRY -> OperatorActionType.RETRY_STEP;
      case RETURN -> OperatorActionType.RETURN_FROM_VENUE;
      case REFUND -> OperatorActionType.REFUND_FROM_CUSTODY;
    };
  }

  private static OperatorActionType actionOf(ReviewOutcome outcome) {
    return switch (outcome) {
      case RELEASE -> OperatorActionType.RELEASE_FROM_REVIEW;
      case REFUND -> OperatorActionType.REFUND_FROM_REVIEW;
    };
  }
}
