package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Takes custody-service's transfer results to the Exchange's Workflow, which applies the one for the reference it
// waits on, once, through an Activity (ADR-0024); nothing is recorded here.
@Service
@RequiredArgsConstructor
public class TransferSettledHandler implements EventHandler<TransferSettled> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(TransferSettled event) {
    workflows.transferSettled(event.exchangeId(), event.reference(), event.result());
  }
}
