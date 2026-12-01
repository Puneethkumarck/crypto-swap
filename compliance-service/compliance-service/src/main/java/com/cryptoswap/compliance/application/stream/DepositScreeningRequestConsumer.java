package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.application.stream.mapper.DepositScreeningRequestMapper;
import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The depositScreeningRequest binding: exchange-service's deposit screening requests (ADR-0014). The binder reads
// the record's JSON into the contract before this consumer runs; a record that cannot be read goes to the
// dead-letter topic without reaching it.
@Component(DepositScreeningRequestConsumer.BINDING)
class DepositScreeningRequestConsumer extends PayloadValidatingConsumer<DepositScreeningRequest> {

  static final String BINDING = "depositScreeningRequest";

  private final EventHandler<DepositScreeningRequestedEvent> handler;
  private final DepositScreeningRequestMapper mapper;

  DepositScreeningRequestConsumer(Validator validator, EventHandler<DepositScreeningRequestedEvent> handler,
    DepositScreeningRequestMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(DepositScreeningRequest request) {
    handler.handle(mapper.toDomain(request));
  }
}
