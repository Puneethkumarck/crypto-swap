package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VenueCreditedHandler implements EventHandler<VenueCredited> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(VenueCredited event) {
    workflows.venueCredited(event.exchangeId(), event.reference());
  }
}
