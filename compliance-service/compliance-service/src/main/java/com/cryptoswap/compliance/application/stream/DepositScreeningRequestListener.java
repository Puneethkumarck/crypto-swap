package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.application.stream.mapper.DepositScreeningRequestMapper;
import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import jakarta.validation.Validator;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Consumes exchange-service's deposit screening requests (ADR-0014). The record's JSON is read into the contract
// before this listener runs; a record that cannot be read goes to the dead-letter topic without reaching it.
@Component
class DepositScreeningRequestListener extends PayloadValidatingConsumer<DepositScreeningRequest> {

  static final String LISTENER = "deposit-screening-request";

  private final EventHandler<DepositScreeningRequestedEvent> handler;
  private final DepositScreeningRequestMapper mapper;

  DepositScreeningRequestListener(Validator validator, EventHandler<DepositScreeningRequestedEvent> handler,
    DepositScreeningRequestMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  // The listener's id is not its group: every listener of the service consumes in spring.kafka.consumer.group-id.
  @KafkaListener(id = LISTENER, idIsGroup = false, topics = "${application.event-routing.inbound." + LISTENER + "}")
  void onMessage(DepositScreeningRequest request) {
    accept(request);
  }

  @Override
  protected void processValid(DepositScreeningRequest request) {
    handler.handle(mapper.toDomain(request));
  }
}
