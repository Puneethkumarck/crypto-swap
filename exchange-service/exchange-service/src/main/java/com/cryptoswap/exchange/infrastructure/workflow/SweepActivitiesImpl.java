package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.AmountReceivedChecker;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.SweepRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// The sweep Activities on the service's worker: the domain reads the funding address, changes the Exchange and
// writes the outbox, reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class SweepActivitiesImpl implements SweepActivities {

  private final AmountReceivedChecker amountReceivedChecker;
  private final SweepRequester sweepRequester;
  private final ExchangeCommandHandler commandHandler;
  private final TransferSignalMapper mapper;

  @Override
  public AmountCheckResult checkAmountReceived(UUID exchangeId) {
    return amountReceivedChecker.check(exchangeId);
  }

  @Override
  public ResultWait requestSweep(UUID exchangeId) {
    return sweepRequester.requestSweep(exchangeId);
  }

  @Override
  public @Nullable ResultWait sweepUnrequested(UUID exchangeId, String cause) {
    return commandHandler.sweepUnrequested(exchangeId, cause).orElse(null);
  }

  @Override
  public void applySweep(UUID exchangeId, TransferSignal result) {
    commandHandler.applySweep(exchangeId, mapper.toResult(result));
  }

  @Override
  public void sweepTimedOut(UUID exchangeId) {
    commandHandler.sweepTimedOut(exchangeId);
  }
}
