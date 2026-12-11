package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ExtraDepositWorkflow {

  @WorkflowMethod
  void run(ExtraDepositStart start);

  @SignalMethod
  void changed();

  @SignalMethod
  void postingResult(PostingSignal result);

  @SignalMethod
  void transferResult(TransferSignal result);

  @SignalMethod
  void screeningResult(ScreeningSignal result);
}
