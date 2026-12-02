package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the sweep of a clear deposit to the Venue (ADR-0002,
// ADR-0024). Each changes nothing when run again.
@ActivityInterface
public interface SweepActivities {

  // Reads the Venue's funding address, then moves the Exchange to the sweep and publishes the transfer request, in
  // one transaction, and says what to wait for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestSweep(UUID exchangeId);

  // Applies custody-service's result received for the sweep.
  @ActivityMethod
  void applySweep(UUID exchangeId, TransferSignal result);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void sweepTimedOut(UUID exchangeId);
}
