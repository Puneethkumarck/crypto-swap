package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreened;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AddressScreenedHandler implements EventHandler<AddressScreened> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(AddressScreened event) {
    workflows.addressScreened(event.exchangeId(), event.reference(), event.decision());
  }
}
