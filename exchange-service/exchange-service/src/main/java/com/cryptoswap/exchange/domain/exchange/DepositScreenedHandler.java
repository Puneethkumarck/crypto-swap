package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreened;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DepositScreenedHandler implements EventHandler<DepositScreened> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(DepositScreened event) {
    workflows.depositScreened(event.exchangeId(), event.reference(), event.decision());
  }
}
