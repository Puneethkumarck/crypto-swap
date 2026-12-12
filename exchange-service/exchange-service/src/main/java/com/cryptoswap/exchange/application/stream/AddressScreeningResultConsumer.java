package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.exchange.application.stream.mapper.AddressScreeningResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreened;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component(AddressScreeningResultConsumer.BINDING)
class AddressScreeningResultConsumer extends PayloadValidatingConsumer<AddressScreeningDecision> {

  static final String BINDING = "addressScreeningResult";

  private final EventHandler<AddressScreened> handler;
  private final AddressScreeningResultMapper mapper;

  AddressScreeningResultConsumer(Validator validator, EventHandler<AddressScreened> handler,
    AddressScreeningResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(AddressScreeningDecision result) {
    handler.handle(mapper.toDomain(result));
  }
}
