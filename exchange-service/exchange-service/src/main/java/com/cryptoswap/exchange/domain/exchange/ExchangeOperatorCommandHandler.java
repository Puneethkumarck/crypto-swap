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

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeOperatorCommandHandler {

  private final ExchangeRepository exchanges;
  private final OperatorActionRepository actions;
  private final EventPublisher<StateChangedEvent> publisher;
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
    actions.save(OperatorAction.record(operator, OperatorActionType.SET_REFUND_ADDRESS,
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), clock));
    log.info("Operator's Refund Address set exchangeId={} stage={} refundRequested={}", exchangeId,
      saved.getCurrentState(), event != null);
    return saved;
  }
}
