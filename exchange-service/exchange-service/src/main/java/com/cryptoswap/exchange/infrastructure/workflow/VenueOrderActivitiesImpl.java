package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class VenueOrderActivitiesImpl implements VenueOrderActivities {

  private final ExchangeCommandHandler commandHandler;
  private final VenueOrderSignalMapper mapper;

  @Override
  public @Nullable ResultWait requestVenueOrder(UUID exchangeId, int number) {
    return commandHandler.requestVenueOrder(exchangeId, number);
  }

  @Override
  public ConversionStep applyVenueOrder(UUID exchangeId, int number, VenueOrderSignal result) {
    return commandHandler.applyVenueOrder(exchangeId, number, mapper.toResult(result));
  }

  @Override
  public void venueOrderTimedOut(UUID exchangeId, int number) {
    commandHandler.venueOrderTimedOut(exchangeId, number);
  }
}
