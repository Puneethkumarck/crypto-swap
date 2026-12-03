package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.application.stream.mapper.DepositNotificationMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositNotified;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The depositNotification binding: custody-service's deposit notifications (ADR-0014), handed to the Exchange's
// Workflow (ADR-0024), or, with no Exchange ID, kept as an unassigned deposit (#44). The binder reads the record's JSON into the contract before this consumer runs; a record that
// cannot be read, or that lacks a field the deposit needs, goes to the dead-letter topic without being retried. A
// Workflow not started yet is retried a bounded number of times.
@Component(DepositNotificationConsumer.BINDING)
class DepositNotificationConsumer extends PayloadValidatingConsumer<DepositNotification> {

  static final String BINDING = "depositNotification";

  private final EventHandler<DepositNotified> handler;
  private final EventHandler<UnassignedDepositNotified> unassignedHandler;
  private final DepositNotificationMapper mapper;

  DepositNotificationConsumer(Validator validator, EventHandler<DepositNotified> handler,
    EventHandler<UnassignedDepositNotified> unassignedHandler, DepositNotificationMapper mapper) {
    super(validator);
    this.handler = handler;
    this.unassignedHandler = unassignedHandler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(DepositNotification notification) {
    if (notification.exchangeId() == null) {
      unassignedHandler.handle(mapper.toUnassigned(notification));
      return;
    }
    handler.handle(mapper.toDomain(notification));
  }
}
