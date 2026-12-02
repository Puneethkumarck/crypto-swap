package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the screening of a confirmed deposit (ADR-0024). Each
// changes nothing when run again.
@ActivityInterface
public interface ScreeningActivities {

  // Moves the Exchange to screening and publishes the request, in one transaction, and says what to wait for: the
  // request's reference and the configured timeout.
  @ActivityMethod
  ScreeningWait requestScreening(UUID exchangeId);

  // Applies the decision received for the request: completes the screening, and holds the deposit in Verifying
  // unless it is proceed.
  @ActivityMethod
  void applyScreening(UUID exchangeId, ScreeningDecision decision);

  // Records that no decision came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void screeningTimedOut(UUID exchangeId);
}
