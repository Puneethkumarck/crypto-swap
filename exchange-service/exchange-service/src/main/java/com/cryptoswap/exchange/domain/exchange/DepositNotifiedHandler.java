package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositFit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepositNotifiedHandler implements EventHandler<DepositNotified> {

  private final ExchangeWorkflowSignals workflows;
  private final ExchangeRepository exchanges;
  private final ExchangeCommandHandler commandHandler;

  @Override
  public void handle(DepositNotified event) {
    var exchangeId = event.exchangeId();
    if (exchangeId == null) {
      log.info("Deposit to an address no Exchange holds skipped transferId={}", event.deposit().transferId());
      return;
    }
    var exchange = exchanges.findByPublicId(exchangeId);
    if (exchange.isPresent() && exchange.get().fitOf(event.deposit()) == DepositFit.EXTRA_DEPOSIT
      && !commandHandler.recordLaterDeposit(exchangeId, event.deposit()).keepsTheAddress()) {
      return;
    }
    workflows.depositSeen(exchangeId, event.deposit());
  }
}
