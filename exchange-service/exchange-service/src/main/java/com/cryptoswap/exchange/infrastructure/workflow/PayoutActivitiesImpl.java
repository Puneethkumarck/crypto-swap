package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// The payout Activities on the service's worker: the domain changes the Exchange and writes the outbox, reading the
// Margin, the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class PayoutActivitiesImpl implements PayoutActivities {

  private final ExchangeCommandHandler commandHandler;
  private final PayoutSignalMapper mapper;

  @Override
  public @Nullable ResultWait requestPayout(UUID exchangeId) {
    return commandHandler.requestPayout(exchangeId);
  }

  @Override
  public PayoutOutcome applyPayout(UUID exchangeId, PayoutSignal result) {
    return commandHandler.applyPayout(exchangeId, mapper.toResult(result));
  }

  @Override
  public void payoutTimedOut(UUID exchangeId) {
    commandHandler.payoutTimedOut(exchangeId);
  }
}
