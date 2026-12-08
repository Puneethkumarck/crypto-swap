package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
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
  private final TransferSignalMapper transferMapper;
  private final VenueOrderSignalMapper venueOrderMapper;
  private final PayoutSignalMapper payoutMapper;

  @Override
  public void depositSeen(UUID exchangeId, SeenDeposit deposit) {
    signal(exchangeId, workflow -> workflow.depositSeen(mapper.toSignal(deposit)),
      "Deposit transferId=%s confirmations=%d".formatted(deposit.transferId(), deposit.confirmations()));
  }

  @Override
  public void depositDropped(UUID exchangeId, String transferId) {
    signal(exchangeId, workflow -> workflow.depositDropped(new DepositDroppedSignal(transferId)),
      "Deposit dropped transferId=%s".formatted(transferId));
  }

  @Override
  public void depositPosted(UUID exchangeId, String reference, PostingOutcome outcome) {
    signal(exchangeId, workflow -> workflow.depositPosted(new PostingSignal(reference, outcome)),
      "Deposit Posting result reference=%s outcome=%s".formatted(reference, outcome));
  }

  @Override
  public void depositScreened(UUID exchangeId, String reference, ScreeningDecision decision) {
    signal(exchangeId, workflow -> workflow.depositScreened(new ScreeningSignal(reference, decision)),
      "Deposit screening decision reference=%s decision=%s".formatted(reference, decision));
  }

  @Override
  public void transferSettled(UUID exchangeId, String reference, TransferResult result) {
    signal(exchangeId, workflow -> workflow.transferSettled(transferMapper.toSignal(reference, result)),
      "Transfer result reference=%s outcome=%s".formatted(reference, result.outcome()));
  }

  @Override
  public void venueCredited(UUID exchangeId, String reference) {
    signal(exchangeId, workflow -> workflow.venueCredited(new CreditSignal(reference)),
      "Venue credit reference=%s".formatted(reference));
  }

  @Override
  public void venueOrderSettled(UUID exchangeId, String reference, VenueOrderResult result) {
    signal(exchangeId, workflow -> workflow.venueOrderSettled(venueOrderMapper.toSignal(reference, result)),
      "Venue Order result reference=%s outcome=%s".formatted(reference, result.outcome()));
  }

  @Override
  public void payoutSettled(UUID exchangeId, String reference, PayoutResult result) {
    signal(exchangeId, workflow -> workflow.payoutSettled(payoutMapper.toSignal(reference, result)),
      "Payout result reference=%s outcome=%s".formatted(reference, result.outcome()));
  }

  // A Workflow in Refund Pending waits for the address, and once the deposit moved to the holding wallet with no deadline
  // (#34), so a closed one never sends the refund: the drop is an ERROR telling an operator to send it (#31).
  @Override
  public void refundAddressGiven(UUID exchangeId) {
    signal(exchangeId, ExchangeWorkflow::refundAddressGiven, "Refund Address given",
      "an operator must send the refund");
  }

  // A Workflow that closed before the answer arrived never acts on it: the drop is an ERROR telling an operator to act
  // on the answer (#32).
  @Override
  public void approvalAnswered(UUID exchangeId) {
    signal(exchangeId, ExchangeWorkflow::approvalAnswered, "Approval answered",
      "an operator must act on the answer");
  }

  private void signal(UUID exchangeId, Consumer<ExchangeWorkflow> signal, String what) {
    signal(exchangeId, signal, what, null);
  }

  // Sends the signal to the Exchange's Workflow; what names the signal in the log lines. A closed Workflow's drop is
  // logged at INFO, or, when operatorAction names what an operator must do instead, at ERROR saying so.
  private void signal(UUID exchangeId, Consumer<ExchangeWorkflow> signal, String what,
    @Nullable String operatorAction) {
    try {
      signal.accept(client.newWorkflowStub(ExchangeWorkflow.class, exchangeId.toString()));
      log.info("Signalled exchangeId={} signal=[{}]", exchangeId, what);
    } catch (WorkflowNotFoundException e) {
      dropIfClosed(exchangeId, what, operatorAction, e);
    } catch (WorkflowServiceException e) {
      throw ExchangeWorkflowUnavailableException.of(exchangeId, e);
    }
  }

  private void dropIfClosed(UUID exchangeId, String what, @Nullable String operatorAction,
    WorkflowNotFoundException refused) {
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
    if (operatorAction == null) {
      log.info("Signal dropped: the Exchange Workflow has closed exchangeId={} status={} signal=[{}]", exchangeId,
        status, what);
      return;
    }
    log.error("Signal dropped: the Exchange Workflow has closed, so {} exchangeId={} status={} signal=[{}]",
      operatorAction, exchangeId, status, what);
  }
}
