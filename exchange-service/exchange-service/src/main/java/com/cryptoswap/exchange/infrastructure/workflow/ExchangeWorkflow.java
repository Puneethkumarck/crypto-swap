package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

// One Exchange's lifecycle on Temporal (ADR-0005, ADR-0024); its Workflow ID is the Exchange ID.
@WorkflowInterface
public interface ExchangeWorkflow {

  @WorkflowMethod
  void run(ExchangeWorkflowStart start);

  // A deposit custody-service reported for this Exchange.
  @SignalMethod
  void depositSeen(DepositSignal deposit);

  // ledger-service's result for this Exchange's deposit Posting.
  @SignalMethod
  void depositPosted(PostingSignal result);

  // A deposit screening decision compliance-service published for this Exchange.
  @SignalMethod
  void depositScreened(ScreeningSignal result);
}
