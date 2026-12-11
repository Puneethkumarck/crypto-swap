package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DropFit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepositDroppedHandler implements EventHandler<DepositDropped> {

  private final ExchangeRepository exchanges;
  private final ExchangeWorkflowSignals workflows;
  private final ExchangeCommandHandler commandHandler;

  @Override
  public void handle(DepositDropped event) {
    var exchangeId = event.exchangeId();
    if (exchangeId == null) {
      log.info("Drop of a deposit to an address no Exchange holds skipped transferId={}", event.transferId());
      return;
    }
    var exchange = exchanges.findByPublicId(exchangeId);
    if (exchange.isPresent() && exchange.get().extraDepositOf(event.transferId()).isPresent()) {
      commandHandler.dropExtraDeposit(exchangeId, event.transferId());
      return;
    }
    if (exchange.isPresent() && exchange.get().dropFitOf(event.transferId()) == DropFit.AFTER_CONFIRMATION) {
      log.error("Deposit dropped after its confirmations, nothing changed, the Exchange waits for an operator "
        + "exchangeId={} transferId={} stage={}", exchangeId, event.transferId(), exchange.get().getCurrentState());
      return;
    }
    workflows.depositDropped(exchangeId, event.transferId());
  }
}
