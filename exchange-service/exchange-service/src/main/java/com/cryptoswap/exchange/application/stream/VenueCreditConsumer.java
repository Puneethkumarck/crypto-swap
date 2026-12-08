package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.VenueCreditMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component(VenueCreditConsumer.BINDING)
class VenueCreditConsumer extends PayloadValidatingConsumer<DepositCreditedEvent> {

  static final String BINDING = "venueCredit";

  private final EventHandler<VenueCredited> handler;
  private final VenueCreditMapper mapper;

  VenueCreditConsumer(Validator validator, EventHandler<VenueCredited> handler, VenueCreditMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(DepositCreditedEvent report) {
    handler.handle(mapper.toDomain(report));
  }
}
