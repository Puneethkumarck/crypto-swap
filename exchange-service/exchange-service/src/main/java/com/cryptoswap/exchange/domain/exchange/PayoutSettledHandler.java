package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Takes venue-service's withdrawal results to the Exchange's Workflow, which applies the one for the payout's
// reference once, through an Activity (ADR-0024); nothing is recorded here.
@Service
@RequiredArgsConstructor
public class PayoutSettledHandler implements EventHandler<PayoutSettled> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(PayoutSettled event) {
    workflows.payoutSettled(event.exchangeId(), event.reference(), event.result());
  }
}
