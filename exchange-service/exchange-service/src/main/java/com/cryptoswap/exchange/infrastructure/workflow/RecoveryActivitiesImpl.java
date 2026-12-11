package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecoveryActivitiesImpl implements RecoveryActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public Recovery carryOut(UUID exchangeId, Exchange.Stage stop) {
    return commandHandler.carryOutRecovery(exchangeId, stop);
  }

  @Override
  public Exchange.@Nullable Stage stopOf(UUID exchangeId) {
    return commandHandler.stopOf(exchangeId).orElse(null);
  }
}
