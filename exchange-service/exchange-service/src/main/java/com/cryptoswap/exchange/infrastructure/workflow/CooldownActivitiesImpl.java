package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CooldownActivitiesImpl implements CooldownActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public Instant startCooldown(UUID exchangeId) {
    return commandHandler.startCooldown(exchangeId);
  }

  @Override
  public void releaseAddress(UUID exchangeId) {
    commandHandler.releaseAddress(exchangeId);
  }

  @Override
  public void holdAddress(UUID exchangeId, String transferId) {
    commandHandler.holdAddress(exchangeId, transferId);
  }
}
