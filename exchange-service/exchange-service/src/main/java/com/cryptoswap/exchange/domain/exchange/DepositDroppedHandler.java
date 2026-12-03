package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DropFit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Takes custody-service's deposit drops to the Exchange's Workflow, which applies them through an Activity
// (ADR-0024, #76); nothing is written here. A drop of a deposit that already has its confirmations changes nothing
// and is logged at ERROR for an operator without a signal, so it reaches one even when the Workflow has completed
// (its Workflow also alerts for a drop it receives once the deposit is confirmed). A drop with no Exchange goes
// from the consumer to UnassignedDepositDroppedHandler (#44); one that reaches here anyway is skipped.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositDroppedHandler implements EventHandler<DepositDropped> {

  private final ExchangeRepository exchanges;
  private final ExchangeWorkflowSignals workflows;

  @Override
  public void handle(DepositDropped event) {
    var exchangeId = event.exchangeId();
    if (exchangeId == null) {
      log.info("Drop of a deposit to an address no Exchange holds skipped transferId={}", event.transferId());
      return;
    }
    var exchange = exchanges.findByPublicId(exchangeId);
    if (exchange.isPresent() && exchange.get().dropFitOf(event.transferId()) == DropFit.AFTER_CONFIRMATION) {
      log.error("Deposit dropped after its confirmations, nothing changed, the Exchange waits for an operator "
        + "exchangeId={} transferId={} stage={}", exchangeId, event.transferId(), exchange.get().getCurrentState());
      return;
    }
    workflows.depositDropped(exchangeId, event.transferId());
  }
}
