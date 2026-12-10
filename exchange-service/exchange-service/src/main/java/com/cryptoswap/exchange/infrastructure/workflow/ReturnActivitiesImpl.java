package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ReturnActivitiesImpl implements ReturnActivities {

  private final ExchangeCommandHandler commandHandler;
  private final PayoutSignalMapper mapper;

  @Override
  public @Nullable ResultWait requestVenueReturn(UUID exchangeId) {
    return commandHandler.requestVenueReturn(exchangeId).orElse(null);
  }

  @Override
  public PayoutOutcome applyVenueReturn(UUID exchangeId, PayoutSignal result) {
    return commandHandler.applyVenueReturn(exchangeId, mapper.toResult(result));
  }

  @Override
  public void venueReturnTimedOut(UUID exchangeId) {
    commandHandler.venueReturnTimedOut(exchangeId);
  }

  @Override
  public ResultWait requestVenueReturnPosting(UUID exchangeId) {
    return commandHandler.requestVenueReturnPosting(exchangeId);
  }

  @Override
  public void applyVenueReturnPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyVenueReturnPosting(exchangeId, outcome);
  }

  @Override
  public void venueReturnPostingTimedOut(UUID exchangeId) {
    commandHandler.venueReturnPostingTimedOut(exchangeId);
  }
}
