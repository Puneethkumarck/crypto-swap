package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Takes ledger-service's results for deposit Postings to the Exchange's Workflow, which applies the one for the
// reference it waits on, once, through an Activity (ADR-0024); nothing is recorded here.
@Service
@RequiredArgsConstructor
public class DepositPostedHandler implements EventHandler<DepositPosted> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(DepositPosted event) {
    workflows.depositPosted(event.exchangeId(), event.reference(), event.outcome());
  }
}
