package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;

// What the Exchange Workflow asks of the service once an Exchange is finished with its Deposit Address (#33): start
// the cooldown, then either release the address or record the transfer that keeps it. Each changes nothing when run
// again, and the release asks for no result (ADR-0029).
@ActivityInterface
public interface CooldownActivities {

  // When the cooldown ends, recorded on its first run.
  @ActivityMethod
  Instant startCooldown(UUID exchangeId);

  @ActivityMethod
  void releaseAddress(UUID exchangeId);

  @ActivityMethod
  void holdAddress(UUID exchangeId, String transferId);
}
