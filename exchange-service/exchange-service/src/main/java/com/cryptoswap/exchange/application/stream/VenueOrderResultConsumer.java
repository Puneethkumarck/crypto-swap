package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.VenueOrderResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component(VenueOrderResultConsumer.BINDING)
class VenueOrderResultConsumer extends PayloadValidatingConsumer<VenueOrderSettledEvent> {

  static final String BINDING = "venueOrderResult";

  private final EventHandler<VenueOrderSettled> handler;
  private final VenueOrderResultMapper mapper;

  VenueOrderResultConsumer(Validator validator, EventHandler<VenueOrderSettled> handler,
    VenueOrderResultMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(VenueOrderSettledEvent result) {
    handler.handle(mapper.toDomain(result));
  }
}
