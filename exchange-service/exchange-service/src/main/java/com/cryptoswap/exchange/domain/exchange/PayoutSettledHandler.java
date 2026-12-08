package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PayoutSettledHandler implements EventHandler<PayoutSettled> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(PayoutSettled event) {
    workflows.payoutSettled(event.exchangeId(), event.reference(), event.result());
  }
}
