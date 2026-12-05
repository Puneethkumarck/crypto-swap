package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import java.util.UUID;

// Reaches an Exchange's Workflow, whose Workflow ID is the Exchange ID (ADR-0024).
public interface ExchangeWorkflowSignals {

  // Hands the Workflow a deposit. A Workflow that has closed takes nothing and that is not a failure; throws
  // ExchangeWorkflowNotStartedException when the Workflow has not started yet, so the caller tries again later.
  void depositSeen(UUID exchangeId, SeenDeposit deposit);

  // Hands the Workflow custody-service's drop of a deposit's transfer (#76), on the same terms as depositSeen.
  void depositDropped(UUID exchangeId, String transferId);

  // Hands the Workflow ledger-service's result for one of the Exchange's Postings (the deposit's or the sweep's) under
  // its reference, on the same terms as depositSeen.
  void depositPosted(UUID exchangeId, String reference, PostingOutcome outcome);

  // Hands the Workflow a deposit screening decision under its reference, on the same terms as depositSeen.
  void depositScreened(UUID exchangeId, String reference, ScreeningDecision decision);

  // Hands the Workflow custody-service's result for one of the Exchange's transfers under its reference, on the same
  // terms as depositSeen.
  void transferSettled(UUID exchangeId, String reference, TransferResult result);

  // Hands the Workflow venue-service's report that the Venue credited the deposit watched under the reference, on the
  // same terms as depositSeen.
  void venueCredited(UUID exchangeId, String reference);

  // Hands the Workflow venue-service's result for one of the Exchange's Venue Orders under its reference, on the same
  // terms as depositSeen.
  void venueOrderSettled(UUID exchangeId, String reference, VenueOrderResult result);

  // Hands the Workflow venue-service's result for the Exchange's payout withdrawal under its reference, on the same
  // terms as depositSeen.
  void payoutSettled(UUID exchangeId, String reference, PayoutResult result);

  // Tells the Workflow the Guest gave the Refund Address it waits for in Refund Pending (#31), on the same terms as
  // depositSeen, except that a closed Workflow is reported for an operator: the refund it waited for is not made.
  void refundAddressGiven(UUID exchangeId);

  // Tells the Exchange's Workflow the Guest answered the new Estimate it waits on in Awaiting Approval (#32).
  void approvalAnswered(UUID exchangeId);
}
