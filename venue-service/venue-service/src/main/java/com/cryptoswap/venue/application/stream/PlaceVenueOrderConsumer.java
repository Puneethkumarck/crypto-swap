package com.cryptoswap.venue.application.stream;

import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.application.stream.mapper.PlaceVenueOrderMapper;
import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component("placeVenueOrder")
class PlaceVenueOrderConsumer extends PayloadValidatingConsumer<PlaceVenueOrderCommand> {

  private final EventHandler<PlaceVenueOrder> handler;
  private final PlaceVenueOrderMapper mapper;

  PlaceVenueOrderConsumer(Validator validator, EventHandler<PlaceVenueOrder> handler, PlaceVenueOrderMapper mapper) {
    super(validator);
    this.handler = handler;
    this.mapper = mapper;
  }

  @Override
  protected void processValid(PlaceVenueOrderCommand command) {
    handler.handle(mapper.toDomain(command));
  }
}
