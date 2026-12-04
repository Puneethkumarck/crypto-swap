package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.exchange.application.stream.mapper.DepositDroppedMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The depositDropped binding: custody-service's drops of deposits it had notified (ADR-0014, #76), handed to the
// Exchange's Workflow (ADR-0024), or, with no Exchange ID, to the unassigned deposit (#44). A record that cannot be read, or that lacks its transfer ID, goes to the
// dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be reached, is
// retried a bounded number of times.
@Component(DepositDroppedConsumer.BINDING)
class DepositDroppedConsumer extends PayloadValidatingConsumer<DepositDroppedNotification> {

  static final String BINDING = "depositDropped";

  private final EventHandler<DepositDropped> handler;
  private final EventHandler<UnassignedDepositDropped> unassignedHandler;
  private final DepositDroppedMapper mapper;

  DepositDroppedConsumer(Validator validator, EventHandler<DepositDropped> handler,
    EventHandler<UnassignedDepositDropped> unassignedHandler, DepositDroppedMapper mapper) {
    super(validator);
    this.handler = handler;
    this.unassignedHandler = unassignedHandler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(DepositDroppedNotification notification) {
    if (notification.exchangeId() == null) {
      unassignedHandler.handle(mapper.toUnassigned(notification));
      return;
    }
    handler.handle(mapper.toDomain(notification));
  }
}
