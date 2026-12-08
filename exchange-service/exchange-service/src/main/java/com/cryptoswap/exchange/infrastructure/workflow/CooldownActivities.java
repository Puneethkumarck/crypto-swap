package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;

@ActivityInterface
public interface CooldownActivities {

  @ActivityMethod
  Instant startCooldown(UUID exchangeId);

  @ActivityMethod
  void releaseAddress(UUID exchangeId);

  @ActivityMethod
  void holdAddress(UUID exchangeId, String transferId);
}
