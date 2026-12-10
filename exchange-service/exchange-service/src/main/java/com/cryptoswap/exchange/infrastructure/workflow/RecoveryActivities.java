package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface RecoveryActivities {

  @ActivityMethod
  Recovery carryOut(UUID exchangeId, Exchange.Stage stop);
}
