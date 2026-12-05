package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service once an Exchange in Awaiting Approval was answered or its deadline
// passed (#32, ADR-0024). It changes nothing when run again.
@ActivityInterface
public interface ApprovalActivities {

  // The answer on file, or, with none by the deadline, TIMED_OUT, which it records. The record decides: an answer
  // saved before this runs is followed even when its signal has not arrived.
  @ActivityMethod
  ApprovalAnswer closeApproval(UUID exchangeId);
}
