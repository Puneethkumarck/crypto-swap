package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SweepPostingActivitiesImpl implements SweepPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestSweepPosting(UUID exchangeId) {
    return commandHandler.requestSweepPosting(exchangeId);
  }

  @Override
  public void applySweepPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    commandHandler.applySweepPosting(exchangeId, reference, outcome);
  }

  @Override
  public void sweepPostingTimedOut(UUID exchangeId) {
    commandHandler.sweepPostingTimedOut(exchangeId);
  }
}
