package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Exchange Workflow asks of the service about the payout of the converted proceeds to the Recipient Address
// (#28). Each changes nothing when run again.
@ActivityInterface
public interface PayoutActivities {

  // Moves the Exchange to Sending, records the payout and publishes the withdrawal request, in one transaction, and
  // says what to wait for: the request's reference and the configured timeout. Null when there is nothing to pay out
  // and the Exchange stopped for an operator.
  @ActivityMethod
  @Nullable
  ResultWait requestPayout(UUID exchangeId);

  // Applies venue-service's result received for the request, and says how the payout stands.
  @ActivityMethod
  PayoutOutcome applyPayout(UUID exchangeId, PayoutSignal result);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void payoutTimedOut(UUID exchangeId);
}
