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

  // custody-service's drop of a deposit's transfer for this Exchange (#76).
  @SignalMethod
  void depositDropped(DepositDroppedSignal drop);

  // ledger-service's result for one of this Exchange's Postings, the deposit's or the sweep's, told apart by its
  // reference.
  @SignalMethod
  void depositPosted(PostingSignal result);

  // A deposit screening decision compliance-service published for this Exchange.
  @SignalMethod
  void depositScreened(ScreeningSignal result);

  // custody-service's result for one of this Exchange's transfers, told apart by its reference.
  @SignalMethod
  void transferSettled(TransferSignal result);

  // venue-service's report that the Venue credited the deposit this Exchange asked it to watch.
  @SignalMethod
  void venueCredited(CreditSignal result);

  // venue-service's result for one of this Exchange's Venue Orders, told apart by its reference.
  @SignalMethod
  void venueOrderSettled(VenueOrderSignal result);

  // venue-service's result for this Exchange's payout withdrawal, told apart by its reference.
  @SignalMethod
  void payoutSettled(PayoutSignal result);

  // The Guest gave the Refund Address this Exchange waits for in Refund Pending (#31). The address is read from the
  // Exchange, not carried here; a second signal changes nothing.
  @SignalMethod
  void refundAddressGiven();

  // The Guest answered the new Estimate this Exchange waits on in Awaiting Approval (#32). The answer is read from the
  // Exchange, not carried here; a second signal changes nothing.
  @SignalMethod
  void approvalAnswered();
}
