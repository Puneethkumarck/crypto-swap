package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.application.config.TemporalProperties;
import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowServiceException;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

@Slf4j
@Component
class TemporalExtraDepositWorkflowSignals implements ExtraDepositWorkflowSignals {

  private final WorkflowClient client;
  private final TransferSignalMapper transferMapper;
  private final String taskQueue;

  TemporalExtraDepositWorkflowSignals(WorkflowClient client, TransferSignalMapper transferMapper,
    TemporalProperties properties) {
    this.client = client;
    this.transferMapper = transferMapper;
    this.taskQueue = properties.taskQueue();
  }

  @Override
  public void changed(UUID exchangeId, String transferId) {
    var workflowId = ExtraDeposit.workflowIdOf(exchangeId, transferId);
    var options = WorkflowOptions.newBuilder()
      .setWorkflowId(workflowId)
      .setTaskQueue(taskQueue)
      .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY)
      .build();
    var workflow = client.newWorkflowStub(ExtraDepositWorkflow.class, options);
    var request = client.newSignalWithStartRequest();
    request.add(workflow::run, new ExtraDepositStart(exchangeId, transferId));
    request.add(workflow::changed);
    try {
      client.signalWithStart(request);
      log.info("Extra deposit Workflow signalled exchangeId={} transferId={} workflowId={}", exchangeId, transferId,
        workflowId);
    } catch (WorkflowExecutionAlreadyStarted e) {
      log.info("Extra deposit Workflow has closed, nothing to change exchangeId={} transferId={} workflowId={}",
        exchangeId, transferId, workflowId);
    } catch (WorkflowServiceException e) {
      throw ExchangeWorkflowUnavailableException.of(exchangeId, e);
    }
  }

  @Override
  public void postingResult(UUID exchangeId, String transferId, String reference, PostingOutcome outcome) {
    signal(exchangeId, transferId, workflow -> workflow.postingResult(new PostingSignal(reference, outcome)),
      "Posting result reference=%s outcome=%s".formatted(reference, outcome));
  }

  @Override
  public void transferResult(UUID exchangeId, String transferId, String reference, TransferResult result) {
    signal(exchangeId, transferId,
      workflow -> workflow.transferResult(transferMapper.toSignal(reference, result)),
      "Return result reference=%s outcome=%s".formatted(reference, result.outcome()));
  }

  @Override
  public void screeningResult(UUID exchangeId, String transferId, String reference, ScreeningDecision decision) {
    signal(exchangeId, transferId, workflow -> workflow.screeningResult(new ScreeningSignal(reference, decision)),
      "Screening decision reference=%s decision=%s".formatted(reference, decision));
  }

  private void signal(UUID exchangeId, String transferId, Consumer<ExtraDepositWorkflow> signal, String what) {
    var workflowId = ExtraDeposit.workflowIdOf(exchangeId, transferId);
    try {
      signal.accept(client.newWorkflowStub(ExtraDepositWorkflow.class, workflowId));
      log.info("Signalled extra deposit exchangeId={} transferId={} signal=[{}]", exchangeId, transferId, what);
    } catch (WorkflowNotFoundException e) {
      log.error("Result dropped: the extra deposit Workflow is not running, an operator must reconcile it "
        + "exchangeId={} transferId={} signal=[{}]", exchangeId, transferId, what);
    } catch (WorkflowServiceException e) {
      throw ExchangeWorkflowUnavailableException.of(exchangeId, e);
    }
  }
}
