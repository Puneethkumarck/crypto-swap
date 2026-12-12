package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreened;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AddressScreenedHandler implements EventHandler<AddressScreened> {

  private final ExchangeWorkflowSignals workflows;
  private final ExtraDepositResults extraDeposits;

  @Override
  public void handle(AddressScreened event) {
    if (extraDeposits.screeningResult(event.exchangeId(), event.reference(), event.decision())) {
      return;
    }
    workflows.addressScreened(event.exchangeId(), event.reference(), event.decision());
  }
}
