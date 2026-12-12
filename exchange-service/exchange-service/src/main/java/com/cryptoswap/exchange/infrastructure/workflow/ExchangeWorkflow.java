package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ExchangeWorkflow {

  @WorkflowMethod
  void run(ExchangeWorkflowStart start);

  @SignalMethod
  void depositSeen(DepositSignal deposit);

  @SignalMethod
  void depositDropped(DepositDroppedSignal drop);

  @SignalMethod
  void depositPosted(PostingSignal result);

  @SignalMethod
  void depositScreened(ScreeningSignal result);

  @SignalMethod
  void addressScreened(AddressScreeningSignal result);

  @SignalMethod
  void transferSettled(TransferSignal result);

  @SignalMethod
  void venueCredited(CreditSignal result);

  @SignalMethod
  void venueOrderSettled(VenueOrderSignal result);

  @SignalMethod
  void payoutSettled(PayoutSignal result);

  @SignalMethod
  void refundAddressGiven();

  @SignalMethod
  void approvalAnswered();

  @SignalMethod
  void reviewDecided();

  @SignalMethod
  void recoveryOrdered();

  @SignalMethod
  void shortfallSettled(ShortfallSignal result);
}
