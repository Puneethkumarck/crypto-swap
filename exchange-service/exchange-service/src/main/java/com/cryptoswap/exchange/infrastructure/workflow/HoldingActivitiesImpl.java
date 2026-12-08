package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.HoldingMoveRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The holding-move Activities on the service's worker: the domain reads the fee estimate, changes the Exchange and
// writes the outbox, reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class HoldingActivitiesImpl implements HoldingActivities {

  private final HoldingMoveRequester moveRequester;
  private final ExchangeCommandHandler commandHandler;
  private final TransferSignalMapper mapper;

  @Override
  public HoldingMoveStart requestMove(UUID exchangeId) {
    return moveRequester.requestMove(exchangeId);
  }

  @Override
  public HoldingMoveStart moveUnrequested(UUID exchangeId, String cause) {
    return commandHandler.holdingMoveUnrequested(exchangeId, cause);
  }

  @Override
  public boolean applyMove(UUID exchangeId, TransferSignal result) {
    return commandHandler.applyHoldingMove(exchangeId, mapper.toResult(result));
  }

  @Override
  public void moveTimedOut(UUID exchangeId) {
    commandHandler.holdingMoveTimedOut(exchangeId);
  }
}
