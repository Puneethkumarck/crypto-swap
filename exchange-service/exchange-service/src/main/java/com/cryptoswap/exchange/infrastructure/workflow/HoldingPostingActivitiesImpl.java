package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class HoldingPostingActivitiesImpl implements HoldingPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestHoldingPosting(UUID exchangeId) {
    return commandHandler.requestHoldingPosting(exchangeId);
  }

  @Override
  public void applyHoldingPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyHoldingPosting(exchangeId, outcome);
  }

  @Override
  public void holdingPostingTimedOut(UUID exchangeId) {
    commandHandler.holdingPostingTimedOut(exchangeId);
  }
}
