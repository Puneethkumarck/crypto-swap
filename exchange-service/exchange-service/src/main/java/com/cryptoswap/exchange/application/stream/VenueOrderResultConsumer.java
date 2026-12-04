package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.VenueOrderResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The venueOrderResult binding: venue-service's Venue Order results (ADR-0014), handed to the Exchange's Workflow
// (ADR-0024). A record that cannot be read, or that breaks the contract (no Exchange ID, reference or outcome, a
// completed result missing a figure, a negative figure, one in the wrong Asset, or more tradable than unfilled), goes
// to the dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be reached,
// is retried a bounded number of times.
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
