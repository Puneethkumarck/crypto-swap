package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PostingActivitiesImpl implements PostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestPosting(UUID exchangeId) {
    return commandHandler.requestPosting(exchangeId);
  }

  @Override
  public void applyPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    commandHandler.applyPosting(exchangeId, reference, outcome);
  }

  @Override
  public void postingTimedOut(UUID exchangeId) {
    commandHandler.postingTimedOut(exchangeId);
  }
}
