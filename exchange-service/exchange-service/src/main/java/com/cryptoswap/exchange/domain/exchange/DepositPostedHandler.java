package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DepositPostedHandler implements EventHandler<DepositPosted> {

  private final ExchangeWorkflowSignals workflows;
  private final ExtraDepositResults extraDeposits;

  @Override
  public void handle(DepositPosted event) {
    if (extraDeposits.postingResult(event.exchangeId(), event.reference(), event.outcome())) {
      return;
    }
    workflows.depositPosted(event.exchangeId(), event.reference(), event.outcome());
  }
}
