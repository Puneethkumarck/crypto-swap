package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DepositActivitiesImpl implements DepositActivities {

  private final ExchangeCommandHandler commandHandler;
  private final DepositSignalMapper mapper;

  @Override
  public DepositProgress recordDeposit(UUID exchangeId, DepositSignal deposit) {
    return commandHandler.recordDeposit(exchangeId, mapper.toSeenDeposit(deposit));
  }

  @Override
  public LaterDeposit recordLaterDeposit(UUID exchangeId, DepositSignal deposit) {
    return commandHandler.recordLaterDeposit(exchangeId, mapper.toSeenDeposit(deposit));
  }

  @Override
  public DepositProgress dropDeposit(UUID exchangeId, String transferId) {
    return commandHandler.dropDeposit(exchangeId, transferId);
  }

  @Override
  public Instant expire(UUID exchangeId) {
    return commandHandler.expire(exchangeId);
  }
}
