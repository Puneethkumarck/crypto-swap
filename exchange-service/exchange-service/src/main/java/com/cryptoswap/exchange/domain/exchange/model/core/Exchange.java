package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

// One Guest swap, from creation through deposit to payout. Its publicId is the Exchange ID, a random
// UUID so status pages cannot be guessed (ADR-0012); the internal id is time-ordered. The Stage is ours
// and maps to the Status a Guest sees; the Exchange Workflow drives it (ADR-0005, ADR-0024), and the
// table below lists every Stage change the record allows (ADR-0011).
@Builder(toBuilder = true, access = PACKAGE)
public record Exchange(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  Channel channel,
  IdempotencyKey idempotencyKey,
  Pair pair,
  Side side,
  CryptoAmount sendAmount,
  CryptoAmount receiveAmount,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String email,
  ActionSecretHash actionSecretHash,
  String depositAddress,
  Instant depositDeadline,
  @Nullable Deposit deposit,
  @Nullable SweepTransfer sweep,
  Instant createdAt,
  List<StageHistory> stageHistory) implements StateProvider<Exchange.Stage> {

  // Our position in the lifecycle, each Stage with its Status. A deposit seen and gaining confirmations is
  // DEPOSIT_CONFIRMING; one with the confirmations its Asset needs is DEPOSIT_CONFIRMED. Its Posting in the Ledger,
  // then its screening, are each a triplet (Architecture standard): requested (TRIGGERED), then done (COMPLETED), or
  // refused or not answered in time, so the Exchange waits for an operator (FAILED). A deposit the screening decision
  // holds is DEPOSIT_HELD, in Verifying, until an operator's review (#38). A clear deposit is then swept to the Venue
  // (SWEEP), the Venue's credit of it is waited for (VENUE_CREDIT), and the move is recorded in the Ledger
  // (SWEEP_POSTING), each a triplet in Exchanging (ADR-0002); a sweep that could not be requested is SWEEP_FAILED with
  // no sweep transfer. An Exchange whose deadline passed with no deposit is EXPIRED, and still takes a first deposit
  // within the late-deposit window.
  public enum Stage {

    AWAITING_DEPOSIT, DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD, SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED, VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED, EXPIRED;

    // The Status a Guest sees; every Stage has exactly one (ADR-0011). The Posting and the screening keep the
    // Exchange in Confirming; the sweep moves it to Exchanging, which it stays in while the sweep is credited and
    // recorded, and while a failed step waits for an operator (#3).
    public Status status() {
      return switch (this) {
        case AWAITING_DEPOSIT -> Status.WAITING;
        case DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED,
          DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED,
          DEPOSIT_SCREENING_FAILED -> Status.CONFIRMING;
        case SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED,
          VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED ->
          Status.EXCHANGING;
        case DEPOSIT_HELD -> Status.VERIFYING;
        case EXPIRED -> Status.EXPIRED;
      };
    }
  }

  // What a Guest sees of the Exchange's progress (CONTEXT.md, Status).
  public enum Status {

    WAITING(false), CONFIRMING(false), EXCHANGING(false), SENDING(false), FINISHED(true), AWAITING_APPROVAL(
      false), VERIFYING(false), FAILED(false), REFUND_PENDING(false), REFUNDED(true), EXPIRED(false);

    private final boolean finalState;

    Status(boolean finalState) {
      this.finalState = finalState;
    }

    // Whether the Exchange can change no more. Failed and Expired are not final: a refund or a late
    // deposit still moves them (#3).
    public boolean isFinalState() {
      return finalState;
    }
  }

  // Every Stage change the record allows (#40 adds the operator's retries of a failed step). A change that moves the
  // Status publishes it on the Status topic (ADR-0006); entering the sweep is one, and its request to custody-service
  // is published by recordSweep, the step after it; so is a sweep that could not be requested, which goes straight to
  // its failed Stage. A triggered Posting asks ledger-service to record the confirmed
  // deposit, a triggered screening asks compliance-service for it, a triggered Venue credit asks venue-service to
  // report the sweep's credit, and a triggered sweep Posting asks ledger-service to record the sweep (ADR-0024); a
  // late result is still applied after a timeout. A late deposit takes an Expired Exchange to Confirming, and a
  // deposit dropped while it gains confirmations takes the Exchange back to Waiting (#76). Every other change
  // publishes nothing.
  static final StateMachine<Stage, Exchange> STATE_MACHINE = StateMachine.<Stage, Exchange>builder()
    .withExceptionProvider(ExchangeStateMachineException::new)
    .withTransition(Stage.AWAITING_DEPOSIT, Stage.DEPOSIT_CONFIRMING, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_CONFIRMING, Stage.DEPOSIT_CONFIRMED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_CONFIRMING, Stage.AWAITING_DEPOSIT, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_CONFIRMED, Stage.DEPOSIT_POSTING_TRIGGERED, Exchange::postingRequested)
    .withTransition(Stage.DEPOSIT_POSTING_TRIGGERED, Stage.DEPOSIT_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_POSTING_TRIGGERED, Stage.DEPOSIT_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_POSTING_FAILED, Stage.DEPOSIT_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_POSTING_COMPLETED, Stage.DEPOSIT_SCREENING_TRIGGERED, Exchange::screeningRequested)
    .withTransition(Stage.DEPOSIT_SCREENING_TRIGGERED, Stage.DEPOSIT_SCREENING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_SCREENING_TRIGGERED, Stage.DEPOSIT_SCREENING_FAILED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_SCREENING_FAILED, Stage.DEPOSIT_SCREENING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.DEPOSIT_HELD, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.SWEEP_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.SWEEP_FAILED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_TRIGGERED, Stage.SWEEP_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_TRIGGERED, Stage.SWEEP_FAILED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_FAILED, Stage.SWEEP_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_COMPLETED, Stage.VENUE_CREDIT_TRIGGERED, Exchange::venueCreditRequested)
    .withTransition(Stage.VENUE_CREDIT_TRIGGERED, Stage.VENUE_CREDIT_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_CREDIT_TRIGGERED, Stage.VENUE_CREDIT_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_CREDIT_FAILED, Stage.VENUE_CREDIT_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_CREDIT_COMPLETED, Stage.SWEEP_POSTING_TRIGGERED, Exchange::sweepPostingRequested)
    .withTransition(Stage.SWEEP_POSTING_TRIGGERED, Stage.SWEEP_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_POSTING_TRIGGERED, Stage.SWEEP_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_POSTING_FAILED, Stage.SWEEP_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.AWAITING_DEPOSIT, Stage.EXPIRED, Exchange::statusChanged)
    .withTransition(Stage.EXPIRED, Stage.DEPOSIT_CONFIRMING, Exchange::statusChanged)
    .build();

  public Exchange {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(channel, "channel");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(sendAmount, "sendAmount");
    Objects.requireNonNull(receiveAmount, "receiveAmount");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(actionSecretHash, "actionSecretHash");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(depositDeadline, "depositDeadline");
    Objects.requireNonNull(createdAt, "createdAt");
    stageHistory = List.copyOf(Objects.requireNonNull(stageHistory, "stageHistory"));
    if (stageHistory.isEmpty()) {
      throw new IllegalArgumentException("An Exchange has at least one Stage");
    }
  }

  // An Exchange in Waiting, under the Exchange ID its creation bound to the idempotency key; its
  // deadline is the deposit window from now.
  public static ExchangeChangeResult createNew(NewExchange created, DepositWindow window, Clock clock) {
    var request = created.request();
    var estimate = created.estimate();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var exchange = Exchange.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(created.exchangeId())
      .version(null)
      .channel(request.channel())
      .idempotencyKey(request.idempotencyKey())
      .pair(estimate.pair())
      .side(estimate.side())
      .sendAmount(estimate.send())
      .receiveAmount(estimate.receive())
      .recipientAddress(request.recipientAddress())
      .refundAddress(request.refundAddress())
      .email(request.email())
      .actionSecretHash(request.actionSecretHash())
      .depositAddress(created.depositAddress())
      .depositDeadline(now.plus(window.duration()))
      .deposit(null)
      .sweep(null)
      .createdAt(now)
      .stageHistory(List.of(StageHistory.newStage(Stage.AWAITING_DEPOSIT, now)))
      .build();
    return new ExchangeChangeResult(exchange, new ExchangeCreated(exchange.publicId(), exchange.depositDeadline()));
  }

  // The steps a deposit custody-service reported takes this Exchange through, in order, for the
  // ExchangeStateUpdater: the first deposit in the Asset the Exchange expects is recorded and moves it to
  // Confirming, a later report of that transfer raises its confirmations, and once they reach the count recorded
  // when the deposit was first seen, the deposit is confirmed. None when the report changes nothing (see fitOf).
  public List<Function<Exchange, ExchangeChangeResult>> depositSteps(SeenDeposit seen, RequiredConfirmations required,
    Clock clock) {
    if (fitOf(seen) != DepositFit.FITS) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    var needed = deposit == null ? required.of(seen.amount().asset()) : deposit.requiredConfirmations();
    if (deposit == null) {
      steps.add(exchange -> exchange.recordDeposit(seen, required, clock));
    } else {
      steps.add(exchange -> exchange.raiseConfirmations(seen));
    }
    if (seen.confirmations() >= needed) {
      steps.add(exchange -> exchange.confirmDeposit(clock));
    }
    return List.copyOf(steps);
  }

  // The step the expiry timer takes this Exchange through, for the ExchangeStateUpdater: a Waiting Exchange
  // expires. None in any other Stage, so a repeated expiry, or one after a deposit, changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> expirySteps(Clock clock) {
    if (getCurrentState() != Stage.AWAITING_DEPOSIT) {
      return List.of();
    }
    return List.of(exchange -> exchange.expire(clock));
  }

  // Moves to Expired: no deposit arrived by the deadline.
  public ExchangeChangeResult expire(Clock clock) {
    return changeStage(Stage.EXPIRED, clock.instant());
  }

  // When the late-deposit window ends. It is measured from the deposit deadline, so it does not move however late
  // the expiry ran.
  public Instant lateDepositDeadline(LateDepositWindow window) {
    return depositDeadline.plus(window.duration());
  }

  // Records the first deposit seen, with the confirmations its Asset needs now, and moves to Confirming.
  public ExchangeChangeResult recordDeposit(SeenDeposit seen, RequiredConfirmations required, Clock clock) {
    var recorded = toBuilder().deposit(Deposit.firstSeen(seen, required)).build();
    return recorded.changeStage(Stage.DEPOSIT_CONFIRMING, clock.instant());
  }

  // Raises the recorded deposit's confirmations to those reported, within Confirming.
  public ExchangeChangeResult raiseConfirmations(SeenDeposit seen) {
    if (deposit == null) {
      throw new IllegalStateException("Exchange %s has no deposit".formatted(publicId));
    }
    return new ExchangeChangeResult(toBuilder().deposit(deposit.withConfirmations(seen.confirmations())).build(),
      null);
  }

  // Confirms a deposit that has the confirmations it needs.
  public ExchangeChangeResult confirmDeposit(Clock clock) {
    if (deposit == null || !deposit.isConfirmed()) {
      throw new IllegalStateException("Exchange %s has no deposit with its confirmations".formatted(publicId));
    }
    return changeStage(Stage.DEPOSIT_CONFIRMED, clock.instant());
  }

  // Whether a reported deposit changes this Exchange, and if not, why: another Asset than the one it expects,
  // another transfer than the one recorded, no more confirmations than recorded, a deposit already confirmed, or
  // a Stage that waits for no deposit. An Expired Exchange takes a first deposit as a Waiting one does.
  public DepositFit fitOf(SeenDeposit seen) {
    if (seen.amount().asset() != pair.send()) {
      return DepositFit.WRONG_ASSET;
    }
    if (deposit != null && !deposit.transferId().equals(seen.transferId())) {
      return DepositFit.OTHER_TRANSFER;
    }
    return switch (getCurrentState()) {
      case AWAITING_DEPOSIT, EXPIRED -> DepositFit.FITS;
      case DEPOSIT_CONFIRMING -> seen.confirmations() > Objects.requireNonNull(deposit).confirmations()
        ? DepositFit.FITS
        : DepositFit.NOT_NEWER;
      case DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED,
        DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD,
        SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED,
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED ->
        DepositFit.ALREADY_CONFIRMED;
    };
  }

  // What custody-service's drop of the transfer means for this Exchange (#76): only a recorded deposit of that
  // transfer counts, and only while it gains confirmations does the drop change the Exchange.
  public DropFit dropFitOf(String transferId) {
    if (deposit == null || !deposit.transferId().equals(transferId)) {
      return DropFit.NOT_RECORDED;
    }
    return getCurrentState() == Stage.DEPOSIT_CONFIRMING ? DropFit.RETURNS_TO_WAITING : DropFit.AFTER_CONFIRMATION;
  }

  // The steps custody-service's drop of the transfer takes this Exchange through, for the ExchangeStateUpdater: a
  // deposit still gaining confirmations is forgotten and the Exchange returns to Waiting. None otherwise, so a drop
  // applied again, or one after the confirmations, changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> dropSteps(String transferId, Clock clock) {
    if (dropFitOf(transferId) != DropFit.RETURNS_TO_WAITING) {
      return List.of();
    }
    return List.of(exchange -> exchange.returnToWaiting(clock));
  }

  // The deposit was dropped while it gained confirmations: the Exchange forgets it and waits for a deposit again,
  // with the same Deposit Address and deadline (#76).
  public ExchangeChangeResult returnToWaiting(Clock clock) {
    return toBuilder().deposit(null).build().changeStage(Stage.AWAITING_DEPOSIT, clock.instant());
  }

  // How far the deposit has come, for the Exchange Workflow.
  public DepositProgress depositProgress() {
    return switch (getCurrentState()) {
      case AWAITING_DEPOSIT, EXPIRED -> DepositProgress.WAITING;
      case DEPOSIT_CONFIRMING -> DepositProgress.CONFIRMING;
      case DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED,
        DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD,
        SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED,
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED ->
        DepositProgress.CONFIRMED;
    };
  }

  // Asks ledger-service to record the confirmed deposit, under the reference of this Stage.
  public ExchangeChangeResult requestPosting(Clock clock) {
    return changeStage(Stage.DEPOSIT_POSTING_TRIGGERED, clock.instant());
  }

  // The steps ledger-service's result takes this Exchange through, for the ExchangeStateUpdater: a recorded Posting
  // completes the step, from the request or after a timeout; a refused one fails it, so the Exchange waits for an
  // operator (ADR-0024). None once the step is completed, or for a refusal once it has failed, so a result applied
  // again changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> postingSteps(PostingOutcome outcome, Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.DEPOSIT_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.DEPOSIT_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the Posting, or no result came in time: the step failed and the Exchange waits for an
  // operator (ADR-0024).
  public ExchangeChangeResult failPosting(Clock clock) {
    return changeStage(Stage.DEPOSIT_POSTING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for ledger-service's result, requested or timed out.
  public boolean awaitsPosting() {
    var stage = getCurrentState();
    return stage == Stage.DEPOSIT_POSTING_TRIGGERED || stage == Stage.DEPOSIT_POSTING_FAILED;
  }

  // Asks compliance-service to screen the recorded deposit, under the reference of this Stage.
  public ExchangeChangeResult requestScreening(Clock clock) {
    return changeStage(Stage.DEPOSIT_SCREENING_TRIGGERED, clock.instant());
  }

  // The steps a screening decision takes this Exchange through, for the ExchangeStateUpdater: a decision arrived,
  // and unless it is proceed, the deposit is held for an operator's review. A refuse is held too: nothing moves
  // without review (#38), and refunds are #30. None once the Exchange has left the screening step, so a decision
  // applied again changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> screeningSteps(ScreeningDecision decision, Clock clock) {
    if (!awaitsScreening()) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    steps.add(exchange -> exchange.changeStage(Stage.DEPOSIT_SCREENING_COMPLETED, clock.instant()));
    if (decision != ScreeningDecision.PROCEED) {
      steps.add(exchange -> exchange.changeStage(Stage.DEPOSIT_HELD, clock.instant()));
    }
    return List.copyOf(steps);
  }

  // No decision came in time: the screening step failed and the Exchange waits for an operator (ADR-0024).
  public ExchangeChangeResult failScreening(Clock clock) {
    return changeStage(Stage.DEPOSIT_SCREENING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for a screening decision, requested or timed out.
  public boolean awaitsScreening() {
    var stage = getCurrentState();
    return stage == Stage.DEPOSIT_SCREENING_TRIGGERED || stage == Stage.DEPOSIT_SCREENING_FAILED;
  }

  // The steps that sweep a clear deposit to the Venue's funding address, for the ExchangeStateUpdater: the move to
  // Exchanging, which publishes the Status change, then the sweep transfer recorded with its request to
  // custody-service (ADR-0002, ADR-0024).
  public List<Function<Exchange, ExchangeChangeResult>> sweepSteps(String fundingAddress, Clock clock) {
    return List.of(exchange -> exchange.changeStage(Stage.SWEEP_TRIGGERED, clock.instant()),
      exchange -> exchange.recordSweep(fundingAddress));
  }

  // Records the sweep transfer of the amount received to the funding address, under the reference of the sweep's
  // Stage, and asks custody-service to send it. Only once, and only once the sweep is triggered.
  public ExchangeChangeResult recordSweep(String fundingAddress) {
    if (getCurrentState() != Stage.SWEEP_TRIGGERED || sweep != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its sweep to be recorded".formatted(publicId));
    }
    var reference = referenceOf(Stage.SWEEP_TRIGGERED);
    var amount = confirmedDeposit().amount();
    var recorded = toBuilder().sweep(SweepTransfer.requested(reference, amount, fundingAddress)).build();
    return new ExchangeChangeResult(recorded, new SweepRequested(publicId, reference, amount, fundingAddress));
  }

  // The steps custody-service's result for the sweep takes this Exchange through, for the ExchangeStateUpdater: a
  // completed sweep records its hash and fee and completes the step, from the request or after a timeout; a failed
  // one fails it, so the Exchange waits for an operator (#40), or, after a timeout already failed the step, only
  // records the transfer as failed. None once the sweep has been reported, so a result applied again changes
  // nothing.
  public List<Function<Exchange, ExchangeChangeResult>> sweepResultSteps(TransferResult result, Clock clock) {
    if (!awaitsSweep()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleSweep(result, clock));
  }

  // Records custody-service's result on the sweep transfer and moves the Stage as sweepResultSteps describes.
  public ExchangeChangeResult settleSweep(TransferResult result, Clock clock) {
    if (sweep == null) {
      throw new IllegalStateException("Exchange %s has no sweep".formatted(publicId));
    }
    var settled = toBuilder().sweep(sweep.settled(result)).build();
    if (result.outcome() == TransferOutcome.COMPLETED) {
      return settled.changeStage(Stage.SWEEP_COMPLETED, clock.instant());
    }
    if (getCurrentState() == Stage.SWEEP_TRIGGERED) {
      return settled.changeStage(Stage.SWEEP_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  // The sweep could not be requested, as the Venue's funding address could not be read (ADR-0024): the Exchange moves
  // to Exchanging in the sweep's failed Stage, with no sweep transfer, and waits for an operator (#40).
  public ExchangeChangeResult failSweepRequest(Clock clock) {
    return changeStage(Stage.SWEEP_FAILED, clock.instant());
  }

  // No sweep result came in time: the step failed and the Exchange waits for an operator (ADR-0024). The transfer
  // stays requested, since nothing is known of it.
  public ExchangeChangeResult failSweep(Clock clock) {
    return changeStage(Stage.SWEEP_FAILED, clock.instant());
  }

  // Whether the Exchange waits for custody-service's result for the sweep: requested, or timed out with nothing
  // reported yet.
  public boolean awaitsSweep() {
    var stage = getCurrentState();
    return sweep != null && sweep.state() == TransferState.REQUESTED
      && (stage == Stage.SWEEP_TRIGGERED || stage == Stage.SWEEP_FAILED);
  }

  // Asks venue-service to report when the Venue has credited the completed sweep, under the reference of this Stage.
  public ExchangeChangeResult requestVenueCredit(Clock clock) {
    return changeStage(Stage.VENUE_CREDIT_TRIGGERED, clock.instant());
  }

  // The step venue-service's credit takes this Exchange through, for the ExchangeStateUpdater: the credit completes
  // the step, from the request or after a timeout. None once completed, so a credit applied again changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> venueCreditSteps(Clock clock) {
    if (!awaitsVenueCredit()) {
      return List.of();
    }
    return List.of(exchange -> exchange.changeStage(Stage.VENUE_CREDIT_COMPLETED, clock.instant()));
  }

  // No credit was reported in time: the step failed and the Exchange waits for an operator (ADR-0024).
  public ExchangeChangeResult failVenueCredit(Clock clock) {
    return changeStage(Stage.VENUE_CREDIT_FAILED, clock.instant());
  }

  // Whether the Exchange waits for the Venue's credit, requested or timed out.
  public boolean awaitsVenueCredit() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_CREDIT_TRIGGERED || stage == Stage.VENUE_CREDIT_FAILED;
  }

  // Asks ledger-service to record the credited sweep, under the reference of this Stage.
  public ExchangeChangeResult requestSweepPosting(Clock clock) {
    return changeStage(Stage.SWEEP_POSTING_TRIGGERED, clock.instant());
  }

  // The steps ledger-service's result for the sweep Posting takes this Exchange through, as postingSteps does for
  // the deposit's: recorded completes the step, from the request or after a timeout; refused fails it. None once
  // completed, or for a refusal once failed.
  public List<Function<Exchange, ExchangeChangeResult>> sweepPostingSteps(PostingOutcome outcome, Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsSweepPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.SWEEP_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.SWEEP_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failSweepPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the sweep Posting, or no result came in time: the step failed and the Exchange waits for
  // an operator (ADR-0024).
  public ExchangeChangeResult failSweepPosting(Clock clock) {
    return changeStage(Stage.SWEEP_POSTING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for ledger-service's result for the sweep Posting, requested or timed out.
  public boolean awaitsSweepPosting() {
    var stage = getCurrentState();
    return stage == Stage.SWEEP_POSTING_TRIGGERED || stage == Stage.SWEEP_POSTING_FAILED;
  }

  // Whether the Exchange has ever been in the Stage, so a change already made is recognised when it is asked again.
  public boolean hasBeen(Stage stage) {
    return stageHistory.stream().anyMatch(entry -> entry.stage() == stage);
  }

  // The idempotent reference of the request a Stage change publishes: the Exchange ID and that Stage (#3).
  public String referenceOf(Stage stage) {
    return publicId + ":" + stage.name();
  }

  // Whether the Exchange waits for an operator because a step took longer than it should; the Guest is told
  // (ADR-0024).
  public boolean isDelayed() {
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_FAILED, SWEEP_FAILED, VENUE_CREDIT_FAILED,
        SWEEP_POSTING_FAILED -> true;
      default -> false;
    };
  }

  // Why the Exchange is in Verifying, or null outside it.
  public @Nullable VerifyingReason verifyingReason() {
    return getCurrentState() == Stage.DEPOSIT_HELD ? VerifyingReason.DEPOSIT_SCREENING : null;
  }

  // A random Exchange ID, never time-based (ADR-0012).
  public static UUID newExchangeId() {
    return UuidCreator.getRandomBased();
  }

  public Status status() {
    return getCurrentState().status();
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Stage getCurrentState() {
    return stageHistory.getLast().stage();
  }

  // Moves to the next Stage, as the table allows, at the given time; the table's action gives the event.
  private ExchangeChangeResult changeStage(Stage next, Instant at) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(stageHistory);
    history.add(StageHistory.newStage(next, at));
    var changed = toBuilder().stageHistory(List.copyOf(history)).build();
    return new ExchangeChangeResult(changed, action.apply(changed));
  }

  // The action of a Stage change that moves the Status: the new Status, at the time of the change.
  private static StateChangedEvent statusChanged(Exchange changed) {
    return new ExchangeStatusChanged(changed.publicId(), changed.status(),
      changed.stageHistory().getLast().changedAt().toInstant());
  }

  // The action of the Posting's trigger: the amount received, for the Ledger.
  private static StateChangedEvent postingRequested(Exchange changed) {
    var deposit = changed.confirmedDeposit();
    return new DepositPostingRequested(changed.publicId(), changed.referenceOf(Stage.DEPOSIT_POSTING_TRIGGERED),
      deposit.amount());
  }

  // The action of the screening's trigger: the deposit, for compliance-service.
  private static StateChangedEvent screeningRequested(Exchange changed) {
    var deposit = changed.confirmedDeposit();
    return new DepositScreeningRequested(changed.publicId(), changed.referenceOf(Stage.DEPOSIT_SCREENING_TRIGGERED),
      changed.depositAddress(), deposit.transactionHash(), deposit.amount());
  }

  // The action of the Venue credit's trigger: the completed sweep's transaction, for venue-service.
  private static StateChangedEvent venueCreditRequested(Exchange changed) {
    var sweep = changed.completedSweep();
    return new VenueCreditRequested(changed.publicId(), changed.referenceOf(Stage.VENUE_CREDIT_TRIGGERED),
      sweep.amount().asset(), Objects.requireNonNull(sweep.transactionHash()));
  }

  // The action of the sweep Posting's trigger: the amount swept and the fee paid, for the Ledger.
  private static StateChangedEvent sweepPostingRequested(Exchange changed) {
    var sweep = changed.completedSweep();
    return new SweepPostingRequested(changed.publicId(), changed.referenceOf(Stage.SWEEP_POSTING_TRIGGERED),
      sweep.amount(), sweep.networkFee());
  }

  private SweepTransfer completedSweep() {
    if (sweep == null || sweep.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed sweep".formatted(publicId));
    }
    return sweep;
  }

  private Deposit confirmedDeposit() {
    if (deposit == null || !deposit.isConfirmed()) {
      throw new IllegalStateException("Exchange %s has no deposit with its confirmations".formatted(publicId));
    }
    return deposit;
  }
}
