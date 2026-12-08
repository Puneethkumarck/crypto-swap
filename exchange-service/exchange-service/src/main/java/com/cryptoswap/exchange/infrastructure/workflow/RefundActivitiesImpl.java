package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.RefundRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveDelay;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// The refund Activities on the service's worker: the domain reads the fee estimate, changes the Exchange and writes the
// outbox, reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class RefundActivitiesImpl implements RefundActivities {

  private final RefundRequester refundRequester;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final HoldingMoveDelay holdingMoveDelay;
  private final TransferSignalMapper mapper;

  @Override
  public @Nullable ResultWait requestRefund(UUID exchangeId, RefundReason reason) {
    return refundRequester.requestRefund(exchangeId, reason).orElse(null);
  }

  @Override
  public @Nullable Instant holdingMoveDueAt(UUID exchangeId) {
    return queryHandler.get(exchangeId).holdingMoveDueAt(holdingMoveDelay);
  }

  @Override
  public @Nullable ResultWait refundUnrequested(UUID exchangeId, RefundReason reason, String cause) {
    return commandHandler.refundUnrequested(exchangeId, reason, cause).orElse(null);
  }

  @Override
  public void applyRefund(UUID exchangeId, TransferSignal result) {
    commandHandler.applyRefund(exchangeId, mapper.toResult(result));
  }

  @Override
  public void refundTimedOut(UUID exchangeId) {
    commandHandler.refundTimedOut(exchangeId);
  }
}
