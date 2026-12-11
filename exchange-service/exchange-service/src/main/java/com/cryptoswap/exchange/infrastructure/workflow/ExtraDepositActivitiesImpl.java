package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositStepper;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ExtraDepositActivitiesImpl implements ExtraDepositActivities {

  private final ExchangeCommandHandler commandHandler;
  private final ExtraDepositStepper stepper;
  private final TransferSignalMapper mapper;

  @Override
  public ExtraDepositStep next(UUID exchangeId, String transferId) {
    return stepper.next(exchangeId, transferId);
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

  @Override
  public void applyScreening(UUID exchangeId, String transferId, ScreeningSignal result) {
    commandHandler.applyExtraDepositScreening(exchangeId, transferId, result.reference(), result.decision());
  }

  @Override
  public void releaseAddressAfterCooldown(UUID exchangeId, String transferId, Instant releaseAt) {
    commandHandler.releaseAddressAfterCooldown(exchangeId, transferId, releaseAt);
  }

  @Override
  public void wakeUp(UUID exchangeId, String transferId, Instant wakeAt) {
    stepper.wakeUp(exchangeId, transferId, wakeAt);
  }
}
