package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;

@ActivityInterface(namePrefix = "ExtraDeposit")
public interface ExtraDepositActivities {

  @ActivityMethod
  ExtraDepositStep next(UUID exchangeId, String transferId);

  @ActivityMethod
  void applyPosting(UUID exchangeId, String transferId, PostingSignal result);

  @ActivityMethod
  void applyTransfer(UUID exchangeId, String transferId, TransferSignal result);

  @ActivityMethod
  void timedOut(UUID exchangeId, String transferId, String reference);

  @ActivityMethod
  void applyScreening(UUID exchangeId, String transferId, ScreeningSignal result);

  @ActivityMethod
  void releaseAddressAfterCooldown(UUID exchangeId, String transferId, Instant releaseAt);

  @ActivityMethod
  void wakeUp(UUID exchangeId, String transferId, Instant wakeAt);
}
