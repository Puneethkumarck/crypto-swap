package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Signals an Exchange's Workflow under its Exchange ID (ADR-0024). Temporal refuses a signal with the same
// WorkflowNotFoundException whether the Workflow never started or has closed, so the Workflow is then described:
// a description means it closed, and signalling a closed Workflow is not an error, so the signal is logged and
// dropped; none means its start, which the outbox relays, has not happened yet, and the caller tries again.
@Slf4j
@Component
@RequiredArgsConstructor
class TemporalExchangeWorkflowSignals implements ExchangeWorkflowSignals {

  private final WorkflowClient client;

  @Override
  public void depositSeen(UUID exchangeId, SeenDeposit deposit) {
    var workflowId = exchangeId.toString();
    try {
      client.newWorkflowStub(ExchangeWorkflow.class, workflowId).depositSeen(DepositSignal.of(deposit));
      log.info("Deposit signalled exchangeId={} transferId={} confirmations={}", exchangeId, deposit.transferId(),
        deposit.confirmations());
    } catch (WorkflowNotFoundException e) {
      try {
        var status = client.newUntypedWorkflowStub(workflowId).describe().getStatus();
        log.info("Deposit dropped: the Exchange Workflow has closed exchangeId={} transferId={} status={}",
          exchangeId, deposit.transferId(), status);
      } catch (WorkflowNotFoundException notStarted) {
        throw ExchangeWorkflowNotStartedException.of(exchangeId, notStarted);
      }
    }
  }
}
