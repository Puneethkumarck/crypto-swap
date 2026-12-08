package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
  @Nullable IdempotencyKey refundAddressKey,
  @Nullable String email,
  ActionSecretHash actionSecretHash,
  String depositAddress,
  Instant depositDeadline,
  @Nullable Deposit deposit,
  @Nullable SweepTransfer sweep,
  List<VenueOrder> venueOrders,
  @Nullable PayoutTransfer payout,
  @Nullable RefundReason refundReason,
  @Nullable RefundTransfer refund,
  @Nullable HoldingMove holdingMove,
  @Nullable Approval approval,
  @Nullable DepositAddressCooldown depositAddressCooldown,
  List<RefundAddressOrder> refundAddressOrders,
  @Nullable IpKey creationIpKey,
  Instant createdAt,
  List<StageHistory> stageHistory) implements StateProvider<Exchange.Stage> {

  // Our position in the lifecycle, each Stage with its Status. A deposit seen and gaining confirmations is
  // DEPOSIT_CONFIRMING; one with the confirmations its Asset needs is DEPOSIT_CONFIRMED. Its Posting in the Ledger,
  // then its screening, are each a triplet (Architecture standard): requested (TRIGGERED), then done (COMPLETED), or
  // refused or not answered in time, so the Exchange waits for an operator (FAILED). A deposit the screening decision
  // holds is DEPOSIT_HELD, in Verifying, until an operator's review (#38). A clear deposit is then swept to the Venue
  // (SWEEP), the Venue's credit of it is waited for (VENUE_CREDIT), and the move is recorded in the Ledger
  // (SWEEP_POSTING), each a triplet in Exchanging (ADR-0002); a sweep that could not be requested is SWEEP_FAILED with
  // no sweep transfer. The amount swept is then converted on the Venue (#26): each Venue Order (VENUE_ORDER) and its
  // Posting in the Ledger (VENUE_ORDER_POSTING) is a triplet in Exchanging, entered once per order; an Exchange that
  // reached its cap of Venue Orders is VENUE_ORDER_FAILED with no order requested. Once the conversion ends the
  // proceeds are paid out (#28): the withdrawal to the Recipient Address (PAYOUT), in Sending, then its Posting in the
  // Ledger (PAYOUT_POSTING), in Finished, each a triplet; a payout whose amount would not be positive is PAYOUT_FAILED
  // with no payout transfer. A clear deposit whose amount is outside the pair's limits is refunded to the Refund Address
  // instead of swept (#30): the refund (REFUND), in Failed until confirmed and in Refunded from then on, then its
  // Posting in the Ledger (REFUND_POSTING), each a triplet; a refund that could not be requested is REFUND_FAILED with
  // no refund transfer, a deposit no larger than the network fee is REFUND_UNAVAILABLE, and an Exchange with no Refund
  // Address is REFUND_ADDRESS_MISSING, in Refund Pending until the Guest gives one (#31), each with no transfer. A clear
  // deposit within the limits whose fresh Estimate drifted beyond the threshold is AWAITING_APPROVAL until the Guest
  // answers or the deadline passes (#32): an approval goes on to the sweep, and a decline or no answer refunds it as
  // UNAPPROVED_REFUND_TRIGGERED, in Refund Pending while in flight (or REFUND_ADDRESS_MISSING first, with no Refund
  // Address). An Exchange whose deadline passed with no deposit is EXPIRED, and still takes a first deposit within the
  // late-deposit window. An Exchange left in REFUND_ADDRESS_MISSING past the holding-move delay has its deposit moved to
  // the holding wallet (#34, ADR-0004): the move (HOLDING_MOVE), then its Posting in the Ledger (HOLDING_POSTING), each
  // a triplet in Refund Pending, a move that could not be requested being HOLDING_MOVE_FAILED with no move transfer,
  // and a Refund Address given later is refunded from the holding wallet as HOLDING_REFUND_TRIGGERED, in Refund Pending
  // while in flight.
  public enum Stage {

    AWAITING_DEPOSIT, DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD, AWAITING_APPROVAL, SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED, VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED, VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED, VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED, PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED, REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE, REFUND_ADDRESS_MISSING, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED, EXPIRED;

    // The Status a Guest sees; every Stage has exactly one (ADR-0011). The Posting and the screening keep the
    // Exchange in Confirming; the sweep moves it to Exchanging, which it stays in while the sweep is credited and
    // recorded and converted on the Venue, and while a failed step waits for an operator (#3). The payout is Sending
    // until the Venue confirms it, and Finished from then on, while its Posting is recorded (#28). A refund is Failed
    // until custody-service confirms it, and Refunded from then on, while its Posting is recorded (#30); a refund after
    // the Guest declined a new Estimate, or did not answer it, is Refund Pending until confirmed (#32). A refund due
    // with no Refund Address on file is Refund Pending until the Guest gives one (#31), and stays Refund Pending while
    // its deposit is moved to the holding wallet and recorded there, and while a refund from there is in flight (#34).
    // A drifted fresh Estimate waits in Awaiting Approval (#32).
    public Status status() {
      return switch (this) {
        case AWAITING_DEPOSIT -> Status.WAITING;
        case DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED,
          DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED,
          DEPOSIT_SCREENING_FAILED -> Status.CONFIRMING;
        case SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED,
          VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED,
          VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED,
          VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED -> Status.EXCHANGING;
        case PAYOUT_TRIGGERED, PAYOUT_FAILED -> Status.SENDING;
        case PAYOUT_COMPLETED, PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED ->
          Status.FINISHED;
        case REFUND_TRIGGERED, REFUND_FAILED, REFUND_UNAVAILABLE -> Status.FAILED;
        case REFUND_ADDRESS_MISSING, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED,
          HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED,
          HOLDING_REFUND_TRIGGERED -> Status.REFUND_PENDING;
        case AWAITING_APPROVAL -> Status.AWAITING_APPROVAL;
        case REFUND_COMPLETED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED ->
          Status.REFUNDED;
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
  // report the sweep's credit, a triggered sweep Posting asks ledger-service to record the sweep, a triggered Venue
  // Order asks venue-service to place it, and a triggered Venue Order Posting asks ledger-service to record its fill
  // and leftover (ADR-0024); a late result is still applied after a timeout. A completed order is followed by its
  // Posting, or straight by the next order when it has nothing to record, and the cap stops the Exchange where the
  // next order would follow. The end of the conversion is followed by the payout, which moves the Exchange to Sending,
  // or to its failed Stage when there is nothing to pay out; its confirmation moves it to Finished, and a triggered
  // payout Posting asks ledger-service to record the payout, its network fee and the Margin (#28). A screened deposit
  // outside the pair's limits moves the Exchange to Failed, into the refund or one of the Stages that stop it with no
  // refund transfer; the refund's request to custody-service is published by recordRefund, the step after it, its
  // confirmation moves the Exchange to Refunded, and a triggered refund Posting asks ledger-service to record the
  // refund and its network fee (#30). One with no Refund Address moves to Refund Pending, and once the Guest gives one
  // (#31) its refund is requested from there as from the screening, each way out moving it to Failed. Past the
  // holding-move delay its deposit is moved to the holding wallet instead (#34): a triggered move asks custody-service
  // for it (published by requestHoldingMove, as by recordRefund), a triggered holding Posting asks ledger-service to
  // record it, and none moves the Status; a refund from there stays in Refund Pending until confirmed, then Refunded.
  // A late deposit takes an Expired Exchange to Confirming, and a deposit dropped while it gains confirmations takes the
  // Exchange back to Waiting (#76). Every other change publishes nothing.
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
    .withTransition(Stage.SWEEP_POSTING_COMPLETED, Stage.VENUE_ORDER_TRIGGERED, Exchange::venueOrderRequested)
    .withTransition(Stage.VENUE_ORDER_TRIGGERED, Stage.VENUE_ORDER_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_TRIGGERED, Stage.VENUE_ORDER_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.VENUE_ORDER_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_COMPLETED, Stage.VENUE_ORDER_POSTING_TRIGGERED,
      Exchange::venueOrderPostingRequested)
    .withTransition(Stage.VENUE_ORDER_COMPLETED, Stage.VENUE_ORDER_TRIGGERED, Exchange::venueOrderRequested)
    .withTransition(Stage.VENUE_ORDER_COMPLETED, Stage.VENUE_ORDER_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_POSTING_TRIGGERED, Stage.VENUE_ORDER_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_POSTING_TRIGGERED, Stage.VENUE_ORDER_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_POSTING_FAILED, Stage.VENUE_ORDER_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_POSTING_COMPLETED, Stage.VENUE_ORDER_TRIGGERED, Exchange::venueOrderRequested)
    .withTransition(Stage.VENUE_ORDER_POSTING_COMPLETED, Stage.VENUE_ORDER_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_COMPLETED, Stage.PAYOUT_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_COMPLETED, Stage.PAYOUT_FAILED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_POSTING_COMPLETED, Stage.PAYOUT_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_POSTING_COMPLETED, Stage.PAYOUT_FAILED, Exchange::statusChanged)
    .withTransition(Stage.PAYOUT_TRIGGERED, Stage.PAYOUT_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.PAYOUT_TRIGGERED, Stage.PAYOUT_FAILED, StateMachine.noAction())
    .withTransition(Stage.PAYOUT_FAILED, Stage.PAYOUT_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.PAYOUT_COMPLETED, Stage.PAYOUT_POSTING_TRIGGERED, Exchange::payoutPostingRequested)
    .withTransition(Stage.PAYOUT_POSTING_TRIGGERED, Stage.PAYOUT_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.PAYOUT_POSTING_TRIGGERED, Stage.PAYOUT_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.PAYOUT_POSTING_FAILED, Stage.PAYOUT_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.AWAITING_APPROVAL, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.SWEEP_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.SWEEP_FAILED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.UNAPPROVED_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.UNAPPROVED_REFUND_TRIGGERED, Stage.REFUND_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.UNAPPROVED_REFUND_TRIGGERED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_TRIGGERED, Stage.REFUND_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_TRIGGERED, Stage.REFUND_FAILED, StateMachine.noAction())
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_COMPLETED, Stage.REFUND_POSTING_TRIGGERED, Exchange::refundPostingRequested)
    .withTransition(Stage.REFUND_POSTING_TRIGGERED, Stage.REFUND_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.REFUND_POSTING_TRIGGERED, Stage.REFUND_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.REFUND_POSTING_FAILED, Stage.REFUND_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.HOLDING_MOVE_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.HOLDING_MOVE_FAILED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_TRIGGERED, Stage.HOLDING_MOVE_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_TRIGGERED, Stage.HOLDING_MOVE_FAILED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.HOLDING_MOVE_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_COMPLETED, Stage.HOLDING_POSTING_TRIGGERED, Exchange::holdingPostingRequested)
    .withTransition(Stage.HOLDING_POSTING_TRIGGERED, Stage.HOLDING_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_TRIGGERED, Stage.HOLDING_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_FAILED, Stage.HOLDING_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_COMPLETED, Stage.HOLDING_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_COMPLETED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_POSTING_COMPLETED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_POSTING_FAILED, Stage.HOLDING_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_FAILED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_POSTING_FAILED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_REFUND_TRIGGERED, Stage.REFUND_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_REFUND_TRIGGERED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_DEPOSIT, Stage.EXPIRED, Exchange::statusChanged)
    .withTransition(Stage.EXPIRED, Stage.DEPOSIT_CONFIRMING, Exchange::statusChanged)
    .build();

  // At most the decimal places Binance keeps balances and withdrawal amounts to, so an ETH payout is never finer than
  // the Venue withdraws (#28; unverified until the vendor sandbox checks, #47).
  static final int VENUE_WITHDRAWAL_DECIMALS = 8;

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
    venueOrders = List.copyOf(Objects.requireNonNull(venueOrders, "venueOrders"));
    refundAddressOrders = List.copyOf(Objects.requireNonNull(refundAddressOrders, "refundAddressOrders"));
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
      .venueOrders(List.of())
      .payout(null)
      .refundReason(null)
      .refund(null)
      .holdingMove(null)
      .approval(null)
      .depositAddressCooldown(null)
      .refundAddressOrders(List.of())
      .creationIpKey(created.creationIpKey())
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

  // Moves to Expired: no deposit arrived by the deadline. The creator's IP key is cleared: an expired Exchange no
  // longer counts against the cap on Exchanges waiting for a deposit (ADR-0027).
  public ExchangeChangeResult expire(Clock clock) {
    return toBuilder().creationIpKey(null).build().changeStage(Stage.EXPIRED, clock.instant());
  }

  // When the late-deposit window ends. It is measured from the deposit deadline, so it does not move however late
  // the expiry ran.
  public Instant lateDepositDeadline(LateDepositWindow window) {
    return depositDeadline.plus(window.duration());
  }

  // Records the first deposit seen, with the confirmations its Asset needs now, and moves to Confirming. The
  // creator's IP key is cleared for good: a funded Exchange no longer counts against the cap on Exchanges waiting for
  // a deposit, even if the deposit is later dropped (ADR-0027).
  public ExchangeChangeResult recordDeposit(SeenDeposit seen, RequiredConfirmations required, Clock clock) {
    var recorded = toBuilder().deposit(Deposit.firstSeen(seen, required)).creationIpKey(null).build();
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
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED,
        VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED,
        VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED,
        PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED,
        REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE,
        REFUND_ADDRESS_MISSING, AWAITING_APPROVAL, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED,
        HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED,
        HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED -> DepositFit.ALREADY_CONFIRMED;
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
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED,
        VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED,
        VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED,
        PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED,
        REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE,
        REFUND_ADDRESS_MISSING, AWAITING_APPROVAL, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED,
        HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED,
        HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED -> DepositProgress.CONFIRMED;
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

  // The Exchange's Venue Order of number n, counted from 1, when it has been requested.
  public Optional<VenueOrder> venueOrder(int number) {
    return venueOrders.stream().filter(order -> order.number() == number).findFirst();
  }

  // The steps that request Venue Order number n, for the ExchangeStateUpdater (#26): the order is recorded and the
  // Stage moves to VENUE_ORDER_TRIGGERED, which asks venue-service to place it. The first order sells the amount swept
  // to the Venue, and each later one the tradable remainder of the order before it, once that order's Posting is
  // recorded, or at once when it had nothing to record. Throws IllegalStateException anywhere else.
  public List<Function<Exchange, ExchangeChangeResult>> venueOrderSteps(int number, Clock clock) {
    var amount = nextVenueOrderAmount(number);
    var order = VenueOrder.requested(number, referenceOf(Stage.VENUE_ORDER_TRIGGERED, number), amount, pair.receive());
    return List.of(exchange -> exchange.withVenueOrder(order).changeStage(Stage.VENUE_ORDER_TRIGGERED,
      clock.instant()));
  }

  // The amount Venue Order number n sells, when the Exchange is at the point that order follows.
  private CryptoAmount nextVenueOrderAmount(int number) {
    if (number == 1 && venueOrders.isEmpty() && getCurrentState() == Stage.SWEEP_POSTING_COMPLETED) {
      return completedSweep().amount();
    }
    var previous = lastVenueOrder();
    if (number > 1 && previous != null && previous.number() == number - 1
      && previous.state() == VenueOrderState.COMPLETED && previous.reprices() && isPastVenueOrder(previous)) {
      return Objects.requireNonNull(previous.tradableRemainder());
    }
    throw new IllegalStateException("Exchange %s cannot request Venue Order %d in %s".formatted(publicId, number,
      getCurrentState()));
  }

  // Whether the Exchange has finished with a completed order: its Posting recorded, or none needed.
  private boolean isPastVenueOrder(VenueOrder order) {
    var stage = getCurrentState();
    return order.posts() ? stage == Stage.VENUE_ORDER_POSTING_COMPLETED : stage == Stage.VENUE_ORDER_COMPLETED;
  }

  // The Exchange reached its cap of Venue Orders where a further one would follow (#26): it stops for an operator in
  // VENUE_ORDER_FAILED, with no order requested.
  public ExchangeChangeResult stopAtVenueOrderCap(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_FAILED, clock.instant());
  }

  // The step venue-service's result for Venue Order number n takes this Exchange through, for the
  // ExchangeStateUpdater: the result is recorded on the order, and a completed order completes the step, from the
  // request or after a timeout, while a failed one fails it, so the Exchange waits for an operator, or, after a
  // timeout already failed the step, is only recorded. None unless order n is the last and still waits for its
  // result, so a result applied again, or one of an earlier order, changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> venueOrderResultSteps(int number, VenueOrderResult result,
    Clock clock) {
    if (!awaitsVenueOrder(number)) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleVenueOrder(result, clock));
  }

  // Records venue-service's result on the last Venue Order and moves the Stage as venueOrderResultSteps describes.
  public ExchangeChangeResult settleVenueOrder(VenueOrderResult result, Clock clock) {
    var last = Objects.requireNonNull(lastVenueOrder(), "a Venue Order to settle");
    var settled = withVenueOrder(last.settled(result));
    if (result.outcome() == VenueOrderOutcome.COMPLETED) {
      return settled.changeStage(Stage.VENUE_ORDER_COMPLETED, clock.instant());
    }
    if (getCurrentState() == Stage.VENUE_ORDER_TRIGGERED) {
      return settled.changeStage(Stage.VENUE_ORDER_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  // No result for the Venue Order came in time: the step failed and the Exchange waits for an operator (ADR-0024). The
  // order stays requested, since nothing is known of it.
  public ExchangeChangeResult failVenueOrder(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_FAILED, clock.instant());
  }

  // Whether Venue Order number n is the last one and waits for venue-service's result, requested or timed out.
  public boolean awaitsVenueOrder(int number) {
    var last = lastVenueOrder();
    var stage = getCurrentState();
    return last != null && last.number() == number && last.state() == VenueOrderState.REQUESTED
      && (stage == Stage.VENUE_ORDER_TRIGGERED || stage == Stage.VENUE_ORDER_FAILED);
  }

  // Asks ledger-service to record the fill and leftover of completed Venue Order number n, under the reference of
  // this Stage and the order's number. Throws IllegalStateException unless order n is the last, completed with
  // something to record.
  public ExchangeChangeResult requestVenueOrderPosting(int number, Clock clock) {
    var last = lastVenueOrder();
    if (last == null || last.number() != number || last.state() != VenueOrderState.COMPLETED || !last.posts()) {
      throw new IllegalStateException("Exchange %s has no Venue Order %d to record".formatted(publicId, number));
    }
    return changeStage(Stage.VENUE_ORDER_POSTING_TRIGGERED, clock.instant());
  }

  // Whether the Posting of Venue Order number n has been requested.
  public boolean hasRequestedVenueOrderPosting(int number) {
    var last = lastVenueOrder();
    if (last == null || last.number() < number) {
      return false;
    }
    if (last.number() > number) {
      return true;
    }
    var stage = getCurrentState();
    return stage == Stage.VENUE_ORDER_POSTING_TRIGGERED || stage == Stage.VENUE_ORDER_POSTING_COMPLETED
      || stage == Stage.VENUE_ORDER_POSTING_FAILED;
  }

  // The steps ledger-service's result for Venue Order number n's Posting takes this Exchange through, as postingSteps
  // does for the deposit's: recorded completes the step, from the request or after a timeout; refused fails it. None
  // unless order n is the last, once completed, or for a refusal once failed.
  public List<Function<Exchange, ExchangeChangeResult>> venueOrderPostingSteps(int number, PostingOutcome outcome,
    Clock clock) {
    var last = lastVenueOrder();
    if (last == null || last.number() != number) {
      return List.of();
    }
    if (outcome == PostingOutcome.POSTED && awaitsVenueOrderPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_ORDER_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.VENUE_ORDER_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failVenueOrderPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the Venue Order's Posting, or no result came in time: the step failed and the Exchange
  // waits for an operator (ADR-0024).
  public ExchangeChangeResult failVenueOrderPosting(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_POSTING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for ledger-service's result for the last Venue Order's Posting, requested or timed
  // out.
  public boolean awaitsVenueOrderPosting() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_ORDER_POSTING_TRIGGERED || stage == Stage.VENUE_ORDER_POSTING_FAILED;
  }

  // Whether the conversion has ended (#26): the last Venue Order completed and left no tradable remainder, and its
  // Posting is recorded when it had something to record.
  public boolean hasConverted() {
    var last = lastVenueOrder();
    return last != null && last.state() == VenueOrderState.COMPLETED && !last.reprices() && isPastVenueOrder(last);
  }

  // The amount to pay out once the conversion has ended (#28): the gross proceeds of every completed Venue Order less
  // their Venue fees, times one less the Margin, as the Estimate builds them in. Rounded down, so it never pays more
  // than the proceeds give, to the receive Asset's decimals and to at most the decimals the Venue withdraws. Throws
  // IllegalStateException before the conversion has ended.
  public CryptoAmount payoutAmount(Margin margin) {
    if (!hasConverted()) {
      throw new IllegalStateException("Exchange %s has not converted its deposit in %s".formatted(publicId,
        getCurrentState()));
    }
    var receive = pair.receive();
    var net = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.proceeds()).value()
        .subtract(Objects.requireNonNull(order.venueFee()).value()))
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    var payout = net.multiply(BigDecimal.ONE.subtract(margin.rate()))
      .setScale(Math.min(receive.decimals(), VENUE_WITHDRAWAL_DECIMALS), RoundingMode.DOWN);
    return new CryptoAmount(payout, receive);
  }

  // The steps that pay out the amount once the conversion has ended, for the ExchangeStateUpdater (#28): the move to
  // Sending, which publishes the Status change, then the payout transfer recorded with its request to venue-service,
  // as for the sweep.
  public List<Function<Exchange, ExchangeChangeResult>> payoutSteps(CryptoAmount amount, Clock clock) {
    return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_TRIGGERED, clock.instant()),
      exchange -> exchange.recordPayout(amount));
  }

  // Records the payout transfer of the amount to the Recipient Address, under the reference of the payout's Stage,
  // and asks venue-service to withdraw it. Only once, and only once the payout is triggered.
  public ExchangeChangeResult recordPayout(CryptoAmount amount) {
    if (getCurrentState() != Stage.PAYOUT_TRIGGERED || payout != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its payout to be recorded".formatted(publicId));
    }
    var reference = referenceOf(Stage.PAYOUT_TRIGGERED);
    var recorded = toBuilder().payout(PayoutTransfer.requested(reference, amount, recipientAddress)).build();
    return new ExchangeChangeResult(recorded, new PayoutRequested(publicId, reference, amount, recipientAddress));
  }

  // The conversion ended with nothing to pay out (#28): the Exchange moves to Sending in the payout's failed Stage,
  // with no payout transfer, and waits for an operator (#40).
  public ExchangeChangeResult stopPayout(Clock clock) {
    return changeStage(Stage.PAYOUT_FAILED, clock.instant());
  }

  // The steps venue-service's result for the payout takes this Exchange through, for the ExchangeStateUpdater: a
  // completed payout records its hash, fee and the amount paid out and completes the step, from the request or after a
  // timeout, which moves the Exchange to Finished; a failed one fails it, so the Exchange waits for an operator (#40),
  // or, after a timeout already failed the step, only records the transfer as failed. None once the payout has been
  // reported, so a result applied again changes nothing.
  public List<Function<Exchange, ExchangeChangeResult>> payoutResultSteps(PayoutResult result, Clock clock) {
    if (!awaitsPayout()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settlePayout(result, clock));
  }

  // Records venue-service's result on the payout transfer and moves the Stage as payoutResultSteps describes.
  public ExchangeChangeResult settlePayout(PayoutResult result, Clock clock) {
    if (payout == null) {
      throw new IllegalStateException("Exchange %s has no payout".formatted(publicId));
    }
    var settled = toBuilder().payout(payout.settled(result)).build();
    if (result.outcome() == PayoutOutcome.COMPLETED) {
      return settled.changeStage(Stage.PAYOUT_COMPLETED, clock.instant());
    }
    if (getCurrentState() == Stage.PAYOUT_TRIGGERED) {
      return settled.changeStage(Stage.PAYOUT_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  // No payout result came in time: the step failed and the Exchange waits for an operator (ADR-0024). The transfer
  // stays requested, since nothing is known of it.
  public ExchangeChangeResult failPayout(Clock clock) {
    return changeStage(Stage.PAYOUT_FAILED, clock.instant());
  }

  // Whether the Exchange waits for venue-service's result for the payout: requested, or timed out with nothing
  // reported yet.
  public boolean awaitsPayout() {
    var stage = getCurrentState();
    return payout != null && payout.state() == TransferState.REQUESTED
      && (stage == Stage.PAYOUT_TRIGGERED || stage == Stage.PAYOUT_FAILED);
  }

  // Asks ledger-service to record the confirmed payout, its network fee, the fees withheld from the Guest and the
  // Margin, under the reference of this Stage.
  public ExchangeChangeResult requestPayoutPosting(Clock clock) {
    return changeStage(Stage.PAYOUT_POSTING_TRIGGERED, clock.instant());
  }

  // The steps ledger-service's result for the payout Posting takes this Exchange through, as postingSteps does for the
  // deposit's: recorded completes the step, from the request or after a timeout; refused fails it. None once
  // completed, or for a refusal once failed.
  public List<Function<Exchange, ExchangeChangeResult>> payoutPostingSteps(PostingOutcome outcome, Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsPayoutPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.PAYOUT_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failPayoutPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the payout Posting, or no result came in time: the step failed and an operator is
  // alerted (ADR-0024). The Guest has the coins, so the Exchange stays Finished.
  public ExchangeChangeResult failPayoutPosting(Clock clock) {
    return changeStage(Stage.PAYOUT_POSTING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for ledger-service's result for the payout Posting, requested or timed out.
  public boolean awaitsPayoutPosting() {
    var stage = getCurrentState();
    return stage == Stage.PAYOUT_POSTING_TRIGGERED || stage == Stage.PAYOUT_POSTING_FAILED;
  }

  // The amount received, once its confirmations are reached: what the check against the pair's limits reads and what
  // a refund returns (#30).
  public CryptoAmount amountReceived() {
    return confirmedDeposit().amount();
  }

  // What a refund of the amount received would withhold for its network fee (#30): the fee estimate for BTC and ETH,
  // which pay their fee in their own Asset, and nothing for a token, whose fee is paid in ETH.
  public CryptoAmount refundWithheld(@Nullable CryptoAmount feeEstimate) {
    var asset = pair.send();
    if (!asset.paysItsOwnNetworkFee()) {
      return new CryptoAmount(BigDecimal.ZERO, asset);
    }
    var fee = Objects.requireNonNull(feeEstimate, "A BTC or ETH refund needs a fee estimate");
    if (fee.asset() != asset) {
      throw new IllegalArgumentException("A %s refund's fee is in %s, got %s".formatted(asset, asset, fee));
    }
    return fee;
  }

  // Whether a refund would send anything: the amount it returns is greater than what it withholds (#30).
  public boolean canRefund(@Nullable CryptoAmount feeEstimate) {
    return refundableAmount().isGreaterThan(refundWithheld(feeEstimate));
  }

  // What a refund returns before its network fee: the amount received, or once the deposit was moved to the holding
  // wallet, the amount moved there (#34).
  public CryptoAmount refundableAmount() {
    return holdingMove == null ? amountReceived() : holdingMove.amount();
  }

  // The steps that refund the amount received to the Refund Address, for the ExchangeStateUpdater: the move to Failed
  // with the reason, which publishes the Status change, then the refund transfer recorded with its request to
  // custody-service (#30, ADR-0024).
  public List<Function<Exchange, ExchangeChangeResult>> refundSteps(RefundReason reason,
    @Nullable CryptoAmount feeEstimate, Clock clock) {
    return List.of(exchange -> {
      var withReason = exchange.withRefundReason(reason);
      return withReason.changeStage(withReason.refundStage(), clock.instant());
    }, exchange -> exchange.recordRefund(feeEstimate));
  }

  // Records the refund transfer of the amount received less what it withholds, to the Refund Address, under the
  // reference of the refund's Stage, and asks custody-service to send it. Only once, and only once the refund is
  // triggered.
  public ExchangeChangeResult recordRefund(@Nullable CryptoAmount feeEstimate) {
    if (refundReason == null || getCurrentState() != refundStage() || refund != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its refund to be recorded".formatted(publicId));
    }
    var destination = Objects.requireNonNull(refundAddress, "A refund needs a Refund Address");
    var withheld = refundWithheld(feeEstimate);
    var sent = CryptoAmount.difference(refundableAmount(), withheld);
    var reference = referenceOf(refundStage());
    var recorded = toBuilder().refund(RefundTransfer.requested(reference, sent, withheld, destination)).build();
    return new ExchangeChangeResult(recorded,
      new RefundRequested(publicId, reference, sent, destination, holdingMove != null));
  }

  // The amount received is no larger than the network fee for returning it, so nothing can be refunded (#30): the
  // Exchange moves to Failed in a Stage nobody moves it from, with no refund transfer and no Posting.
  public ExchangeChangeResult stopRefundUnavailable(RefundReason reason, Clock clock) {
    return withRefundReason(reason).changeStage(Stage.REFUND_UNAVAILABLE, clock.instant());
  }

  // No Refund Address is on file, so nothing can be sent (#30): the Exchange moves to Refund Pending with no refund
  // transfer and waits for the Guest to give one (#31).
  public ExchangeChangeResult stopWithoutRefundAddress(RefundReason reason, Clock clock) {
    return withRefundReason(reason).changeStage(Stage.REFUND_ADDRESS_MISSING, clock.instant());
  }

  // Whether the Exchange waits in Refund Pending for the Guest's Refund Address: none is on file yet (#31), before or
  // after its deposit is moved to the holding wallet, but not while that move waits for an operator (#34).
  public boolean awaitsRefundAddress() {
    return refundAddress == null && switch (getCurrentState()) {
      case REFUND_ADDRESS_MISSING, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED, HOLDING_POSTING_TRIGGERED,
        HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED -> true;
      default -> false;
    };
  }

  // Whether the refund was decided once and for all, so asking for it again changes nothing: a reason is recorded,
  // unless the Exchange is in Refund Pending, before its deposit is moved or once the move is recorded in the Ledger,
  // and a Refund Address has since been given, whose refund is still to be requested (#31, #34).
  public boolean isRefundDecided() {
    return refundReason != null && !(refundAddress != null && switch (getCurrentState()) {
      case REFUND_ADDRESS_MISSING, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED -> true;
      default -> false;
    });
  }

  // Whether the Guest already gave this Refund Address with this Idempotency-Key, so a retry is answered as it was
  // and changes nothing (Architecture standard, Idempotency keys). Throws IdempotencyException when the key was given
  // with another address: a key never names two requests.
  public boolean refundAddressGivenWith(String address, IdempotencyKey key) {
    if (!key.equals(refundAddressKey)) {
      return false;
    }
    if (!address.equals(refundAddress)) {
      throw IdempotencyException.keyReused(key);
    }
    return true;
  }

  // Records the Refund Address the Guest gave in Refund Pending, with the Idempotency-Key it came with and no Stage
  // change, and tells the Workflow, which then requests the refund (#31). Throws RefundAddressNotWantedException
  // unless the Exchange waits for one.
  public ExchangeChangeResult giveRefundAddress(String address, IdempotencyKey key) {
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(key, "key");
    if (!awaitsRefundAddress()) {
      throw RefundAddressNotWantedException.of(publicId);
    }
    return new ExchangeChangeResult(toBuilder().refundAddress(address).refundAddressKey(key).build(),
      new RefundAddressGiven(publicId));
  }

  // Whether an operator may put a Refund Address on file (#42): until the refund is requested, so not once a refund
  // transfer is recorded or its Stage entered, nor in Refund Pending once an address is on file (its refund is being
  // requested), nor when nothing will be refunded (Finished, Expired, or a deposit no larger than the fee), nor while a
  // failed move to the holding wallet waits for an operator, as no Workflow would be told of it (#34).
  public boolean refundAddressSettable() {
    var stage = getCurrentState();
    var status = stage.status();
    return refund == null
      && status != Status.FINISHED && status != Status.EXPIRED && status != Status.REFUNDED
      && stage != Stage.REFUND_TRIGGERED && stage != Stage.UNAPPROVED_REFUND_TRIGGERED
      && stage != Stage.REFUND_UNAVAILABLE && stage != Stage.HOLDING_REFUND_TRIGGERED
      && stage != Stage.HOLDING_MOVE_FAILED
      && !(refundAddress != null && status == Status.REFUND_PENDING);
  }

  // Whether an operator already posted this order, under its Idempotency-Key, so a retry is answered as it was and
  // changes nothing. Throws IdempotencyException when the key came with another address or reason.
  public boolean refundAddressSetWith(RefundAddressOrder order) {
    var earlier = refundAddressOrders.stream()
      .filter(posted -> posted.idempotencyKey().equals(order.idempotencyKey()))
      .findFirst();
    if (earlier.isEmpty()) {
      return false;
    }
    if (!earlier.get().equals(order)) {
      throw IdempotencyException.refundAddressKeyReused(order.idempotencyKey());
    }
    return true;
  }

  // Puts an operator's Refund Address on file in place of any there, keeping the order (#42). The Guest's key goes
  // with the Guest's address it named, so a Guest's retry is answered as a new request, not as a replay. An Exchange waiting in
  // Refund Pending for one tells the Workflow, which then requests the refund, as for a Guest's address (#31); in any
  // other Stage nothing moves, and a later refund goes to this address. Throws RefundAddressNotSettableException
  // unless refundAddressSettable.
  public ExchangeChangeResult setRefundAddress(RefundAddressOrder order) {
    Objects.requireNonNull(order, "order");
    if (!refundAddressSettable()) {
      throw RefundAddressNotSettableException.of(publicId);
    }
    var orders = new ArrayList<>(refundAddressOrders);
    orders.add(order);
    var updated = toBuilder().refundAddress(order.refundAddress()).refundAddressKey(null).refundAddressOrders(orders)
      .build();
    return new ExchangeChangeResult(updated, awaitsRefundAddress() ? new RefundAddressGiven(publicId) : null);
  }

  // The refund could not be requested, as the network fee could not be read (ADR-0024): the Exchange moves to Failed
  // in the refund's failed Stage, with no refund transfer, and waits for an operator (#40).
  public ExchangeChangeResult failRefundRequest(RefundReason reason, Clock clock) {
    return withRefundReason(reason).changeStage(Stage.REFUND_FAILED, clock.instant());
  }

  // The steps custody-service's result for the refund takes this Exchange through, for the ExchangeStateUpdater, as
  // sweepResultSteps does for the sweep's: a completed refund records its hash and fee and moves the Exchange to
  // Refunded, from the request or after a timeout; a failed one fails the step, or after a timeout only records the
  // transfer as failed. None once the refund has been reported.
  public List<Function<Exchange, ExchangeChangeResult>> refundResultSteps(TransferResult result, Clock clock) {
    if (!awaitsRefund()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleRefund(result, clock));
  }

  // Records custody-service's result on the refund transfer and moves the Stage as refundResultSteps describes.
  public ExchangeChangeResult settleRefund(TransferResult result, Clock clock) {
    if (refund == null) {
      throw new IllegalStateException("Exchange %s has no refund".formatted(publicId));
    }
    var settled = toBuilder().refund(refund.settled(result)).build();
    if (result.outcome() == TransferOutcome.COMPLETED) {
      return settled.changeStage(Stage.REFUND_COMPLETED, clock.instant());
    }
    if (getCurrentState() == refundStage()) {
      return settled.changeStage(Stage.REFUND_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  // No refund result came in time: the step failed and the Exchange waits for an operator (ADR-0024). The transfer
  // stays requested, since nothing is known of it.
  public ExchangeChangeResult failRefund(Clock clock) {
    return changeStage(Stage.REFUND_FAILED, clock.instant());
  }

  // Whether the Exchange waits for custody-service's result for the refund: requested, or timed out with nothing
  // reported yet.
  public boolean awaitsRefund() {
    var stage = getCurrentState();
    return refund != null && refund.state() == TransferState.REQUESTED
      && (stage == refundStage() || stage == Stage.REFUND_FAILED);
  }

  // Asks ledger-service to record the confirmed refund and its network fee, under the reference of this Stage.
  public ExchangeChangeResult requestRefundPosting(Clock clock) {
    return changeStage(Stage.REFUND_POSTING_TRIGGERED, clock.instant());
  }

  // The steps ledger-service's result for the refund Posting takes this Exchange through, as postingSteps does for
  // the deposit's: recorded completes the step, from the request or after a timeout; refused fails it. None once
  // completed, or for a refusal once failed.
  public List<Function<Exchange, ExchangeChangeResult>> refundPostingSteps(PostingOutcome outcome, Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsRefundPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.REFUND_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.REFUND_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failRefundPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the refund Posting, or no result came in time: the step failed and an operator is alerted
  // (ADR-0024). The Guest has the coins, so the Exchange stays Refunded.
  public ExchangeChangeResult failRefundPosting(Clock clock) {
    return changeStage(Stage.REFUND_POSTING_FAILED, clock.instant());
  }

  // Whether the Exchange waits for ledger-service's result for the refund Posting, requested or timed out.
  public boolean awaitsRefundPosting() {
    var stage = getCurrentState();
    return stage == Stage.REFUND_POSTING_TRIGGERED || stage == Stage.REFUND_POSTING_FAILED;
  }

  // When the deposit of an Exchange in Refund Pending with no Refund Address is due to move to the holding wallet
  // (#34): the time it last entered REFUND_ADDRESS_MISSING plus the delay. Null in any other Stage.
  public @Nullable Instant holdingMoveDueAt(HoldingMoveDelay delay) {
    if (getCurrentState() != Stage.REFUND_ADDRESS_MISSING) {
      return null;
    }
    return stageHistory.getLast().changedAt().toInstant().plus(delay.duration());
  }

  // Whether the deposit is worth moving to the holding wallet: larger than what the move and the later refund would
  // each withhold for their network fee, the fee estimate for BTC and ETH, nothing for a token (#34, ADR-0004).
  public boolean canMoveToHolding(@Nullable CryptoAmount feeEstimate) {
    var withheld = refundWithheld(feeEstimate);
    return CryptoAmount.difference(amountReceived(), withheld).isGreaterThan(withheld);
  }

  // Moves the deposit of an Exchange in Refund Pending with no Refund Address to the holding wallet (#34): the move
  // Stage is entered with no Status change, the move of the amount received less what it withholds for the network fee
  // is recorded under that Stage's reference, and custody-service is asked to send it. Throws
  // ExchangeStateMachineException, which is retried, outside Refund Pending, and IllegalStateException with a Refund
  // Address on file or once a move is recorded.
  public ExchangeChangeResult requestHoldingMove(@Nullable CryptoAmount feeEstimate, Clock clock) {
    if (refundAddress != null || holdingMove != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its move to the holding wallet"
        .formatted(publicId));
    }
    var withheld = refundWithheld(feeEstimate);
    var moved = CryptoAmount.difference(amountReceived(), withheld);
    var entered = changeStage(Stage.HOLDING_MOVE_TRIGGERED, clock.instant()).exchange();
    var reference = referenceOf(Stage.HOLDING_MOVE_TRIGGERED);
    var recorded = entered.toBuilder().holdingMove(HoldingMove.requested(reference, moved, withheld)).build();
    return new ExchangeChangeResult(recorded, new HoldingMoveRequested(publicId, reference, moved));
  }

  // The move could not be requested, as the network fee could not be read (ADR-0024): the Exchange stops for an
  // operator in the move's failed Stage, with no move transfer (#40).
  public ExchangeChangeResult failHoldingMoveRequest(Clock clock) {
    return changeStage(Stage.HOLDING_MOVE_FAILED, clock.instant());
  }

  // The steps custody-service's result for the move takes this Exchange through, as refundResultSteps does for the
  // refund's: a completed move records its hash and fee and moves the Exchange to HOLDING_MOVE_COMPLETED, from the
  // request or after a timeout; a failed one fails the step, or after a timeout only records the transfer as failed.
  // None once the move has been reported.
  public List<Function<Exchange, ExchangeChangeResult>> holdingMoveResultSteps(TransferResult result, Clock clock) {
    if (!awaitsHoldingMove()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleHoldingMove(result, clock));
  }

  // Records custody-service's result on the move and moves the Stage as holdingMoveResultSteps describes.
  public ExchangeChangeResult settleHoldingMove(TransferResult result, Clock clock) {
    if (holdingMove == null) {
      throw new IllegalStateException("Exchange %s has no move to the holding wallet".formatted(publicId));
    }
    var settled = toBuilder().holdingMove(holdingMove.settled(result)).build();
    if (result.outcome() == TransferOutcome.COMPLETED) {
      return settled.changeStage(Stage.HOLDING_MOVE_COMPLETED, clock.instant());
    }
    if (getCurrentState() == Stage.HOLDING_MOVE_TRIGGERED) {
      return settled.changeStage(Stage.HOLDING_MOVE_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  // No result for the move came in time: the step failed and the Exchange waits for an operator (ADR-0024). The
  // transfer stays requested, so a late result is still applied.
  public ExchangeChangeResult failHoldingMove(Clock clock) {
    return changeStage(Stage.HOLDING_MOVE_FAILED, clock.instant());
  }

  // Whether the Exchange waits for custody-service's result for the move: requested, or timed out with nothing
  // reported.
  public boolean awaitsHoldingMove() {
    var stage = getCurrentState();
    return holdingMove != null && holdingMove.state() == TransferState.REQUESTED
      && (stage == Stage.HOLDING_MOVE_TRIGGERED || stage == Stage.HOLDING_MOVE_FAILED);
  }

  // Asks ledger-service to record the confirmed move, under the reference of this Stage (#34).
  public ExchangeChangeResult requestHoldingPosting(Clock clock) {
    return changeStage(Stage.HOLDING_POSTING_TRIGGERED, clock.instant());
  }

  // The steps ledger-service's result for the move's Posting takes this Exchange through, as refundPostingSteps does:
  // recorded completes the step, from the request or after a timeout; refused fails it. None otherwise.
  public List<Function<Exchange, ExchangeChangeResult>> holdingPostingSteps(PostingOutcome outcome, Clock clock) {
    var stage = getCurrentState();
    if (outcome == PostingOutcome.POSTED
      && (stage == Stage.HOLDING_POSTING_TRIGGERED || stage == Stage.HOLDING_POSTING_FAILED)) {
      return List.of(exchange -> exchange.changeStage(Stage.HOLDING_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && stage == Stage.HOLDING_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failHoldingPosting(clock));
    }
    return List.of();
  }

  // ledger-service refused the move's Posting, or no result came in time: an operator is alerted (ADR-0024). The coins
  // are in the holding wallet, so the Exchange goes on waiting for the Guest's claim.
  public ExchangeChangeResult failHoldingPosting(Clock clock) {
    return changeStage(Stage.HOLDING_POSTING_FAILED, clock.instant());
  }

  // The move once custody-service confirmed it.
  public HoldingMove completedHoldingMove() {
    if (holdingMove == null || holdingMove.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed move to the holding wallet".formatted(publicId));
    }
    return holdingMove;
  }

  // The Stage a refund of this Exchange is in while in flight, from its reason (#32). Throws IllegalStateException
  // before a refund is due.
  public Stage refundStage() {
    if (refundReason == null) {
      throw new IllegalStateException("Exchange %s has no refund due".formatted(publicId));
    }
    return holdingMove == null ? refundReason.refundStage() : Stage.HOLDING_REFUND_TRIGGERED;
  }

  // Whether the fresh Estimate's receive amount for the amount received is worse than the original Estimate beyond
  // the threshold (ADR-0003, #32): the original receive amount is scaled to the amount received (original receive x
  // received / original send, the decision on #32), and a fresh one below that less the threshold has drifted; one at
  // the threshold or better has not.
  public boolean hasDrifted(CryptoAmount freshReceive, ApprovalThreshold threshold) {
    if (freshReceive.asset() != pair.receive()) {
      throw new IllegalArgumentException("A fresh Estimate of %s is in %s, got %s".formatted(pair, pair.receive(),
        freshReceive));
    }
    var expected = receiveAmount.value().multiply(amountReceived().value())
      .divide(sendAmount.value(), MathContext.DECIMAL128);
    var lowest = expected.multiply(BigDecimal.ONE.subtract(threshold.fraction()));
    return freshReceive.value().compareTo(lowest) < 0;
  }

  // The fresh Estimate drifted beyond the threshold (#32): the Exchange moves to Awaiting Approval, publishing the
  // Status change, with the fresh Estimate and the deadline for the Guest's answer, the timeout from now.
  public ExchangeChangeResult awaitApproval(CryptoAmount freshReceive, ApprovalTimeout timeout, Clock clock) {
    var now = clock.instant();
    return toBuilder().approval(Approval.awaiting(freshReceive, now.plus(timeout.duration()))).build()
      .changeStage(Stage.AWAITING_APPROVAL, now);
  }

  // Whether the Exchange waits for the Guest's answer: in Awaiting Approval, with no answer on file and the deadline
  // not yet passed.
  public boolean awaitsApproval(Clock clock) {
    return getCurrentState() == Stage.AWAITING_APPROVAL && approval != null && approval.answer() == null
      && clock.instant().isBefore(approval.deadline());
  }

  // Whether the Guest already gave this answer with this Idempotency-Key, so a retry is answered as it was and changes
  // nothing (Architecture standard, Idempotency keys). Throws IdempotencyException when the key came with the other
  // answer: a key never names two requests.
  public boolean approvalAnsweredWith(ApprovalAnswer answer, IdempotencyKey key) {
    if (approval == null || !key.equals(approval.answerKey())) {
      return false;
    }
    if (answer != approval.answer()) {
      throw IdempotencyException.keyReused(key);
    }
    return true;
  }

  // Records the Guest's answer to the new Estimate, with its Idempotency-Key and no Stage change, and tells the
  // Workflow, which then sweeps or refunds (#32). Throws ApprovalNotWantedException unless the Exchange waits for one.
  public ExchangeChangeResult answerApproval(ApprovalAnswer answer, IdempotencyKey key, Clock clock) {
    Objects.requireNonNull(answer, "answer");
    Objects.requireNonNull(key, "key");
    if (!awaitsApproval(clock)) {
      throw ApprovalNotWantedException.of(publicId);
    }
    var answered = Objects.requireNonNull(approval).answered(answer, key, clock.instant());
    return new ExchangeChangeResult(toBuilder().approval(answered).build(), new ApprovalAnswered(publicId));
  }

  // The deadline for the Guest's answer passed (#32): an answer already on file stands, so one saved before the
  // timer's Activity ran is followed; with none, the Exchange records that the time ran out. No Stage change and no
  // event. Throws IllegalStateException when the Exchange never waited for an answer.
  public ExchangeChangeResult closeApproval(Clock clock) {
    if (approval == null) {
      throw new IllegalStateException("Exchange %s never waited for an answer".formatted(publicId));
    }
    if (approval.answer() != null) {
      return new ExchangeChangeResult(this, null);
    }
    return new ExchangeChangeResult(toBuilder().approval(approval.timedOut(clock.instant())).build(), null);
  }

  private Exchange withRefundReason(RefundReason reason) {
    return toBuilder().refundReason(Objects.requireNonNull(reason, "reason")).build();
  }

  // The gross proceeds of every completed Venue Order, in the receive Asset: what the fill Postings recorded as owed
  // to the Guest.
  public CryptoAmount grossProceeds() {
    var gross = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.proceeds()).value())
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(gross, pair.receive());
  }

  // The Venue fees of every completed Venue Order, in the receive Asset: what the fill Postings recorded as paid to
  // the Venue, and what the payout withholds from the Guest (#126).
  public CryptoAmount venueFees() {
    var fees = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.venueFee()).value())
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(fees, pair.receive());
  }

  private List<VenueOrder> completedVenueOrders() {
    return venueOrders.stream().filter(order -> order.state() == VenueOrderState.COMPLETED).toList();
  }

  // The last Venue Order requested, or null before the first.
  public @Nullable VenueOrder lastVenueOrder() {
    return venueOrders.isEmpty() ? null : venueOrders.getLast();
  }

  // The Exchange with the order recorded: it replaces the order of its number, or follows the last.
  private Exchange withVenueOrder(VenueOrder order) {
    var orders = new ArrayList<>(venueOrders.stream().filter(each -> each.number() != order.number()).toList());
    orders.add(order);
    return toBuilder().venueOrders(List.copyOf(orders)).build();
  }

  // Whether the Exchange has ever been in the Stage, so a change already made is recognised when it is asked again.
  public boolean hasBeen(Stage stage) {
    return stageHistory.stream().anyMatch(entry -> entry.stage() == stage);
  }

  // The idempotent reference of the request a Stage change publishes: the Exchange ID and that Stage (#3).
  public String referenceOf(Stage stage) {
    return publicId + ":" + stage.name();
  }

  // The idempotent reference of a request a Stage entered once per Venue Order publishes: the Exchange ID, that Stage
  // and the order's number (#26).
  public String referenceOf(Stage stage, int number) {
    return referenceOf(stage) + ":" + number;
  }

  // Whether the Exchange waits for an operator because a step took longer than it should; the Guest is told
  // (ADR-0024). Not once Finished or Refunded: a payout or refund Posting that failed alerts an operator, but the Guest
  // has the coins. A refund that failed waits for an operator; one with nothing to refund waits for nobody (#30), and
  // one with no Refund Address waits for the Guest (#31).
  public boolean isDelayed() {
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_FAILED, SWEEP_FAILED, VENUE_CREDIT_FAILED,
        SWEEP_POSTING_FAILED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_FAILED, PAYOUT_FAILED, REFUND_FAILED,
        HOLDING_MOVE_FAILED -> true;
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

  // The Exchange is finished with its Deposit Address (#33): its payout's or its refund's Posting result is applied,
  // or it is Expired and its late-deposit window has ended. The cooldown starts, ending the cooldown from now, with no
  // Stage change and no event. Throws ExchangeStateMachineException, which is retried, in any other Stage, before the
  // late-deposit window ends, or once a cooldown is recorded.
  public ExchangeChangeResult startCooldown(AddressCooldown cooldown, LateDepositWindow window, Clock clock) {
    var now = clock.instant();
    if (depositAddressCooldown != null || !isFinishedWithAddress(window, now)) {
      throw new ExchangeStateMachineException(this, "start the Deposit Address cooldown");
    }
    var started = DepositAddressCooldown.endingAt(now.plus(cooldown.duration()));
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(started).build(), null);
  }

  // The cooldown ended with no other transfer on the address (#33): the release is recorded and custody-service is
  // asked for it, with no Stage change (ADR-0029). Throws ExchangeStateMachineException, which is retried, with no
  // cooldown, before it ends, or once it is settled.
  public ExchangeChangeResult releaseAddress(Clock clock) {
    var now = clock.instant();
    if (depositAddressCooldown == null || now.isBefore(depositAddressCooldown.endsAt())
      || depositAddressCooldown.isReleased() || depositAddressCooldown.isHeld()) {
      throw new ExchangeStateMachineException(this, "release its Deposit Address");
    }
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(depositAddressCooldown.released(now)).build(),
      new DepositAddressReleaseRequested(publicId));
  }

  // A transfer other than the Exchange's deposit was seen on the address (#33): it keeps the address for an operator,
  // recorded with no Stage change and no event. A transfer recorded already keeps it, so a second one changes
  // nothing. Throws ExchangeStateMachineException, which is retried, with no cooldown or once it was released.
  public ExchangeChangeResult holdAddress(String transferId, Clock clock) {
    Objects.requireNonNull(transferId, "transferId");
    if (depositAddressCooldown == null || depositAddressCooldown.isReleased()) {
      throw new ExchangeStateMachineException(this, "keep its Deposit Address");
    }
    if (depositAddressCooldown.isHeld()) {
      return new ExchangeChangeResult(this, null);
    }
    var held = depositAddressCooldown.heldBy(transferId, clock.instant());
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(held).build(), null);
  }

  private boolean isFinishedWithAddress(LateDepositWindow window, Instant now) {
    return switch (getCurrentState()) {
      case PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED,
        HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, REFUND_UNAVAILABLE -> true;
      case EXPIRED -> !now.isBefore(lateDepositDeadline(window));
      default -> false;
    };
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

  // The action of a Venue Order's trigger: the last order recorded, for venue-service.
  private static StateChangedEvent venueOrderRequested(Exchange changed) {
    var order = Objects.requireNonNull(changed.lastVenueOrder(), "a Venue Order to request");
    return new VenueOrderRequested(changed.publicId(), order.reference(), order.amount(), order.receiveAsset());
  }

  // The action of a Venue Order Posting's trigger: the last order's fill, fee and leftover, for the Ledger.
  private static StateChangedEvent venueOrderPostingRequested(Exchange changed) {
    var order = Objects.requireNonNull(changed.lastVenueOrder(), "a Venue Order to record");
    return new VenueOrderPostingRequested(changed.publicId(),
      changed.referenceOf(Stage.VENUE_ORDER_POSTING_TRIGGERED, order.number()), order.number(),
      Objects.requireNonNull(order.sold()), Objects.requireNonNull(order.proceeds()),
      Objects.requireNonNull(order.venueFee()), order.leftover());
  }

  // The action of the payout Posting's trigger, for the Ledger: what the Guest received, the network fee, the Venue
  // fees, and the Margin, what the Exchange owed the Guest and neither paid out nor withheld for the fees the Guest
  // bears (#126). The Margin keeps the rounding of the payout amount.
  private static StateChangedEvent payoutPostingRequested(Exchange changed) {
    var payout = changed.completedPayout();
    var paidOut = Objects.requireNonNull(payout.paidOut());
    var networkFee = Objects.requireNonNull(payout.networkFee());
    var venueFees = changed.venueFees();
    var margin = CryptoAmount.difference(CryptoAmount.difference(CryptoAmount.difference(changed.grossProceeds(),
      paidOut), networkFee), venueFees);
    return new PayoutPostingRequested(changed.publicId(), changed.referenceOf(Stage.PAYOUT_POSTING_TRIGGERED),
      paidOut, networkFee, venueFees, margin);
  }

  // The action of the refund Posting's trigger: the deposit, the amount sent, the amount withheld and the fee
  // custody-service reported, for the Ledger.
  private static StateChangedEvent refundPostingRequested(Exchange changed) {
    var refund = changed.completedRefund();
    return new RefundPostingRequested(changed.publicId(), changed.referenceOf(Stage.REFUND_POSTING_TRIGGERED),
      changed.refundableAmount(), refund.amount(), refund.withheld(), refund.networkFee(),
      changed.holdingMove() != null);
  }

  // The action of the holding Posting's trigger: the amount moved, what was withheld for the move's fee, and the fee
  // custody-service reported, for the Ledger (#34).
  private static StateChangedEvent holdingPostingRequested(Exchange changed) {
    var move = changed.completedHoldingMove();
    return new HoldingPostingRequested(changed.publicId(), changed.referenceOf(Stage.HOLDING_POSTING_TRIGGERED),
      move.amount(), move.withheld(), move.networkFee());
  }

  // The refund once custody-service confirmed it.
  public RefundTransfer completedRefund() {
    if (refund == null || refund.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed refund".formatted(publicId));
    }
    return refund;
  }

  // The payout once the Venue confirmed it.
  public PayoutTransfer completedPayout() {
    if (payout == null || payout.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed payout".formatted(publicId));
    }
    return payout;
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
