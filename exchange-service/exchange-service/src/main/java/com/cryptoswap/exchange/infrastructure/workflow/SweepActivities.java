package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Exchange Workflow asks of the service about the sweep of a clear deposit to the Venue (ADR-0002,
// ADR-0024). Each changes nothing when run again.
@ActivityInterface
public interface SweepActivities {

  // Reads the pair's terms fresh from venue-service and checks the amount received against the limits, both included
  // (#30), then the fresh Estimate against the original (#32), before the sweep. A drift moves the Exchange to Awaiting
  // Approval and answers its deadline; nothing else is written. Once the sweep is requested, Awaiting Approval
  // entered, or a refund for the amount due, it answers from the record.
  @ActivityMethod
  AmountCheckResult checkAmountReceived(UUID exchangeId);

  // Reads the Venue's funding address, then moves the Exchange to the sweep and publishes the transfer request, in
  // one transaction, and says what to wait for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestSweep(UUID exchangeId);

  // Called once requestSweep has failed for good, with the failure: the sweep's wait when an earlier attempt requested
  // the sweep after all; otherwise stops the Exchange for an operator and gives null.
  @ActivityMethod
  @Nullable
  ResultWait sweepUnrequested(UUID exchangeId, String cause);

  // Applies custody-service's result received for the sweep.
  @ActivityMethod
  void applySweep(UUID exchangeId, TransferSignal result);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void sweepTimedOut(UUID exchangeId);
}
