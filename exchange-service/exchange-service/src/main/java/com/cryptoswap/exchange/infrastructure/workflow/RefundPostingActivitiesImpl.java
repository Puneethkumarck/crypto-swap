package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RefundPostingActivitiesImpl implements RefundPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestRefundPosting(UUID exchangeId) {
    return commandHandler.requestRefundPosting(exchangeId);
  }

  @Override
  public void applyRefundPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    commandHandler.applyRefundPosting(exchangeId, reference, outcome);
  }

  @Override
  public void refundPostingTimedOut(UUID exchangeId) {
    commandHandler.refundPostingTimedOut(exchangeId);
  }
}
