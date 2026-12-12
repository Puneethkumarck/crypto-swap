package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.application.stream.mapper.AddressScreeningRequestMapper;
import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component(AddressScreeningRequestConsumer.BINDING)
class AddressScreeningRequestConsumer extends PayloadValidatingConsumer<AddressScreeningRequest> {

  static final String BINDING = "addressScreeningRequest";

  private final EventHandler<AddressScreeningRequestedEvent> handler;
  private final AddressScreeningRequestMapper mapper;

  AddressScreeningRequestConsumer(Validator validator, EventHandler<AddressScreeningRequestedEvent> handler,
    AddressScreeningRequestMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(AddressScreeningRequest request) {
    handler.handle(mapper.toDomain(request));
  }
}
