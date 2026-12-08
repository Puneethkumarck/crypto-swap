package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface ApprovalActivities {

  @ActivityMethod
  ApprovalAnswer closeApproval(UUID exchangeId);
}
