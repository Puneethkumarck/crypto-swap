package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ApprovalActivitiesImpl implements ApprovalActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ApprovalAnswer closeApproval(UUID exchangeId) {
    return commandHandler.closeApproval(exchangeId);
  }
}
