package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The operator actions that change an Exchange, each in one transaction with its operator action record (ADR-0026).
// The Exchange is read again, its replay and Stage checked again, then saved under its version, so a change the
// Workflow or a Guest made meanwhile makes this one fail rather than be lost. Log lines name the Exchange, never the
// operator or the address.
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeOperatorCommandHandler {

  private final ExchangeRepository exchanges;
  private final OperatorActionRepository actions;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  // Puts an operator's Refund Address on file (#42). A retry of an order already applied answers the Exchange as it
  // is. Throws ExchangeNotFoundException, IdempotencyException and RefundAddressNotSettableException.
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
    actions.save(OperatorAction.record(operator, OperatorActionType.SET_REFUND_ADDRESS,
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), clock));
    log.info("Operator's Refund Address set exchangeId={} stage={} refundRequested={}", exchangeId,
      saved.getCurrentState(), event != null);
    return saved;
  }
}
