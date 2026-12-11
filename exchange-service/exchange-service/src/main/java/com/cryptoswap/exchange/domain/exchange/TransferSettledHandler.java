package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TransferSettledHandler implements EventHandler<TransferSettled> {

  private final ExchangeWorkflowSignals workflows;
  private final ExtraDepositResults extraDeposits;

  @Override
  public void handle(TransferSettled event) {
    if (extraDeposits.transferResult(event.exchangeId(), event.reference(), event.result())) {
      return;
    }
    workflows.transferSettled(event.exchangeId(), event.reference(), event.result());
  }
}
