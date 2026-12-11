package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class ExtraDepositWorkflowImpl implements ExtraDepositWorkflow {

  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
    .setStartToCloseTimeout(Duration.ofSeconds(30))
    .setRetryOptions(RetryOptions.newBuilder()
      .setInitialInterval(Duration.ofSeconds(1))
      .setMaximumInterval(Duration.ofMinutes(1))
      .build())
    .build();

  private static final String WAKE_UP = "cooldown-deposit-wake-up";

  private final ExtraDepositActivities activities = Workflow.newActivityStub(ExtraDepositActivities.class, ACTIVITY);
  private final Map<String, PostingSignal> postingResults = new LinkedHashMap<>();
  private final Map<String, TransferSignal> transferResults = new LinkedHashMap<>();
  private final Map<String, ScreeningSignal> screeningResults = new LinkedHashMap<>();
  private int changes;

  @Override
  public void run(ExtraDepositStart start) {
    var exchangeId = start.exchangeId();
    var transferId = start.transferId();
    while (true) {
      var seen = changes;
      var step = activities.next(exchangeId, transferId);
      if (step.settled()) {
        releaseAfterTheCooldown(exchangeId, transferId, step.releaseAt());
        return;
      }
      var awaited = step.awaited();
      if (awaited == null) {
        waitForAChange(exchangeId, transferId, step.wakeAt(), seen);
        continue;
      }
      var answered = Workflow.await(awaited.timeout(), () -> hasResult(awaited) || changes > seen);
      if (!answered) {
        activities.timedOut(exchangeId, transferId, awaited.reference());
        Workflow.await(() -> hasResult(awaited) || changes > seen);
      }
      apply(exchangeId, transferId, awaited);
    }
  }

  private void waitForAChange(UUID exchangeId, String transferId, @Nullable Instant wakeAt, int seen) {
    if (wakeAt == null || Workflow.getVersion(WAKE_UP, Workflow.DEFAULT_VERSION, 1) == Workflow.DEFAULT_VERSION) {
      Workflow.await(() -> changes > seen);
      return;
    }
    var untilWake = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), wakeAt);
    var changed = untilWake.isPositive() && Workflow.await(untilWake, () -> changes > seen);
    if (!changed) {
      activities.wakeUp(exchangeId, transferId, wakeAt);
    }
  }

  private void releaseAfterTheCooldown(UUID exchangeId, String transferId, @Nullable Instant releaseAt) {
    if (releaseAt == null) {
      return;
    }
    var untilEnd = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), releaseAt);
    if (untilEnd.isPositive()) {
      Workflow.sleep(untilEnd);
    }
    activities.releaseAddressAfterCooldown(exchangeId, transferId, releaseAt);
  }

  private boolean hasResult(ResultWait awaited) {
    return postingResults.containsKey(awaited.reference()) || transferResults.containsKey(awaited.reference())
      || screeningResults.keySet().stream().anyMatch(reference -> sameStep(reference, awaited.reference()));
  }

  private static boolean sameStep(String reference, String awaited) {
    return reference.substring(0, reference.lastIndexOf(':')).equals(awaited.substring(0, awaited.lastIndexOf(':')));
  }

  private void apply(UUID exchangeId, String transferId, ResultWait awaited) {
    var posted = postingResults.remove(awaited.reference());
    if (posted != null) {
      activities.applyPosting(exchangeId, transferId, posted);
    }
    var transferred = transferResults.remove(awaited.reference());
    if (transferred != null) {
      activities.applyTransfer(exchangeId, transferId, transferred);
    }
    var screened = screeningResults.keySet().stream().filter(reference -> sameStep(reference, awaited.reference()))
      .toList();
    for (var reference : screened) {
      activities.applyScreening(exchangeId, transferId, Objects.requireNonNull(screeningResults.remove(reference)));
    }
  }

  @Override
  public void changed() {
    changes++;
  }

  @Override
  public void postingResult(PostingSignal result) {
    postingResults.put(result.reference(), result);
  }

  @Override
  public void transferResult(TransferSignal result) {
    transferResults.put(result.reference(), result);
  }

  @Override
  public void screeningResult(ScreeningSignal result) {
    screeningResults.put(result.reference(), result);
  }
}
