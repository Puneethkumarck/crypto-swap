package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ExtraDepositActivitiesImpl implements ExtraDepositActivities {

  private final ExchangeCommandHandler commandHandler;
  private final TransferSignalMapper mapper;

  @Override
  public ExtraDepositStep next(UUID exchangeId, String transferId) {
    return commandHandler.nextExtraDepositStep(exchangeId, transferId);
  }

  @Override
  public void applyPosting(UUID exchangeId, String transferId, PostingSignal result) {
    commandHandler.applyExtraDepositPosting(exchangeId, transferId, result.reference(), result.outcome());
  }

  @Override
  public void applyTransfer(UUID exchangeId, String transferId, TransferSignal result) {
    commandHandler.applyExtraDepositTransfer(exchangeId, transferId, result.reference(), mapper.toResult(result));
  }

  @Override
  public void timedOut(UUID exchangeId, String transferId, String reference) {
    commandHandler.extraDepositTimedOut(exchangeId, transferId, reference);
  }
}
