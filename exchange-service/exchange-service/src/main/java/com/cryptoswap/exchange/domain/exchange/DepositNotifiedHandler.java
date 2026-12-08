package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepositNotifiedHandler implements EventHandler<DepositNotified> {

  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(DepositNotified event) {
    var exchangeId = event.exchangeId();
    if (exchangeId == null) {
      log.info("Deposit to an address no Exchange holds skipped transferId={}", event.deposit().transferId());
      return;
    }
    workflows.depositSeen(exchangeId, event.deposit());
  }
}
