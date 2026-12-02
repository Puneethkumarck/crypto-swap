package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Signals an Exchange's Workflow under its Exchange ID (ADR-0024). Temporal refuses a signal with the same
// WorkflowNotFoundException whether the Workflow never started or has closed, so the Workflow is then described:
// only a closed one has its signal logged and dropped, since signalling a closed Workflow is not an error. None,
// or one running by now because the outbox relayed its start in between, means the caller tries again. So does a
// Temporal that does not answer or refuses the call (WorkflowServiceException), after the client's own retries.
@Slf4j
@Component
@RequiredArgsConstructor
class TemporalExchangeWorkflowSignals implements ExchangeWorkflowSignals {

  private static final Set<WorkflowExecutionStatus> CLOSED = EnumSet.of(
    WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED,
    WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_FAILED,
    WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_CANCELED,
    WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED,
    WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TIMED_OUT);

  private final WorkflowClient client;
  private final DepositSignalMapper mapper;

  @Override
  public void depositSeen(UUID exchangeId, SeenDeposit deposit) {
    var workflowId = exchangeId.toString();
    try {
      client.newWorkflowStub(ExchangeWorkflow.class, workflowId).depositSeen(mapper.toSignal(deposit));
      log.info("Deposit signalled exchangeId={} transferId={} confirmations={}", exchangeId, deposit.transferId(),
        deposit.confirmations());
    } catch (WorkflowNotFoundException e) {
      dropIfClosed(exchangeId, deposit, e);
    } catch (WorkflowServiceException e) {
      throw ExchangeWorkflowUnavailableException.of(exchangeId, e);
    }
  }

  private void dropIfClosed(UUID exchangeId, SeenDeposit deposit, WorkflowNotFoundException refused) {
    WorkflowExecutionStatus status;
    try {
      status = client.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus();
    } catch (WorkflowNotFoundException notStarted) {
      throw ExchangeWorkflowNotStartedException.of(exchangeId, notStarted);
    } catch (WorkflowServiceException e) {
      throw ExchangeWorkflowUnavailableException.of(exchangeId, e);
    }
    if (!CLOSED.contains(status)) {
      throw ExchangeWorkflowNotStartedException.of(exchangeId, refused);
    }
    log.info("Deposit dropped: the Exchange Workflow has closed exchangeId={} transferId={} status={}", exchangeId,
      deposit.transferId(), status);
  }
}
