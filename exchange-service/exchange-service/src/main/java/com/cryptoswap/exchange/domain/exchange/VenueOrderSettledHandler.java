package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VenueOrderSettledHandler implements EventHandler<VenueOrderSettled> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(VenueOrderSettled event) {
    workflows.venueOrderSettled(event.exchangeId(), event.reference(), event.result());
  }
}
