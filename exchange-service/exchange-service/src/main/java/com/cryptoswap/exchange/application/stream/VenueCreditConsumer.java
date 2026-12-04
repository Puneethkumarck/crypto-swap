package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.stream.mapper.VenueCreditMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

// The venueCredit binding: venue-service's reports that the Venue credited a sweep (ADR-0014), handed to the
// Exchange's Workflow (ADR-0024). A record that cannot be read, or that lacks its Exchange ID or reference, goes to
// the dead-letter topic without being retried. A Workflow not started yet, or a Temporal that cannot be reached, is
// retried a bounded number of times.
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
