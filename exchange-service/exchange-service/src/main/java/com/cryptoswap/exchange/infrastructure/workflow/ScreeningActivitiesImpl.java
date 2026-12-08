package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ScreeningActivitiesImpl implements ScreeningActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestScreening(UUID exchangeId) {
    return commandHandler.requestScreening(exchangeId);
  }

  @Override
  public void applyScreening(UUID exchangeId, ScreeningDecision decision) {
    commandHandler.applyScreening(exchangeId, decision);
  }

  @Override
  public void screeningTimedOut(UUID exchangeId) {
    commandHandler.screeningTimedOut(exchangeId);
  }

  @Override
  public ReviewOutcome reviewOutcome(UUID exchangeId) {
    return commandHandler.reviewOutcome(exchangeId);
  }
}
