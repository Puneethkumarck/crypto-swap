package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.HeldRefundAddressNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RecoveryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RecoveryOrdered;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ReviewDecided;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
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
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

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
  @Nullable RefundScreening refundScreening,
  @Nullable HoldingMove holdingMove,
  @Nullable Approval approval,
  @Nullable Review review,
  @Nullable DepositAddressCooldown depositAddressCooldown,
  List<RefundAddressOrder> refundAddressOrders,
  List<String> refusedPostings,
  List<OperatorRecovery> recoveries,
  @Nullable VenueReturnTransfer venueReturn,
  @Nullable String heldRefundAddress,
  List<HeldRefundAddressOrder> heldRefundAddressOrders,
  List<SeenDeposit> depositCandidates,
  List<ExtraDeposit> extraDeposits,
  @Nullable IpKey creationIpKey,
  Instant createdAt,
  List<StageHistory> stageHistory) implements StateProvider<Exchange.Stage> {

  public enum Stage {

    AWAITING_DEPOSIT, DEPOSIT_CONFIRMING, DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD, DEPOSIT_RELEASED, DEPOSIT_REFUSED, AWAITING_APPROVAL, SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED, VENUE_CREDIT_COMPLETED, VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED, VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED, VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED, PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED, REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE, REFUND_ADDRESS_MISSING, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED, VENUE_RETURN_ADDRESS_MISSING, VENUE_RETURN_TRIGGERED, VENUE_RETURN_COMPLETED, VENUE_RETURN_FAILED, VENUE_RETURN_POSTING_TRIGGERED, VENUE_RETURN_POSTING_COMPLETED, VENUE_RETURN_POSTING_FAILED, REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_COMPLETED, REFUND_SCREENING_FAILED, VENUE_SELL_BACK_TRIGGERED, VENUE_SELL_BACK_COMPLETED, VENUE_SELL_BACK_FAILED, VENUE_SELL_BACK_POSTING_TRIGGERED, VENUE_SELL_BACK_POSTING_COMPLETED, VENUE_SELL_BACK_POSTING_FAILED, VENUE_RETURN_SHORTFALL_TRIGGERED, VENUE_RETURN_SHORTFALL_COMPLETED, VENUE_RETURN_SHORTFALL_FAILED, VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, VENUE_RETURN_SURPLUS_POSTING_COMPLETED, VENUE_RETURN_SURPLUS_POSTING_FAILED, EXPIRED;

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
        case REFUND_TRIGGERED, REFUND_FAILED, REFUND_UNAVAILABLE, VENUE_RETURN_TRIGGERED, VENUE_RETURN_FAILED,
          VENUE_SELL_BACK_TRIGGERED, VENUE_SELL_BACK_COMPLETED, VENUE_SELL_BACK_FAILED,
          VENUE_SELL_BACK_POSTING_TRIGGERED, VENUE_SELL_BACK_POSTING_COMPLETED, VENUE_SELL_BACK_POSTING_FAILED,
          VENUE_RETURN_SHORTFALL_TRIGGERED, VENUE_RETURN_SHORTFALL_COMPLETED, VENUE_RETURN_SHORTFALL_FAILED,
          VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
          VENUE_RETURN_SURPLUS_POSTING_FAILED -> Status.FAILED;
        case REFUND_ADDRESS_MISSING, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED,
          HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED,
          HOLDING_REFUND_TRIGGERED, VENUE_RETURN_ADDRESS_MISSING, REFUND_SCREENING_TRIGGERED,
          REFUND_SCREENING_COMPLETED, REFUND_SCREENING_FAILED -> Status.REFUND_PENDING;
        case AWAITING_APPROVAL -> Status.AWAITING_APPROVAL;
        case REFUND_COMPLETED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED,
          VENUE_RETURN_COMPLETED, VENUE_RETURN_POSTING_TRIGGERED, VENUE_RETURN_POSTING_COMPLETED,
          VENUE_RETURN_POSTING_FAILED -> Status.REFUNDED;
        case DEPOSIT_HELD, DEPOSIT_RELEASED, DEPOSIT_REFUSED -> Status.VERIFYING;
        case EXPIRED -> Status.EXPIRED;
      };
    }
  }

  public enum Status {

    WAITING(false), CONFIRMING(false), EXCHANGING(false), SENDING(false), FINISHED(true), AWAITING_APPROVAL(
      false), VERIFYING(false), FAILED(false), REFUND_PENDING(false), REFUNDED(true), EXPIRED(false);

    private final boolean finalState;

    Status(boolean finalState) {
      this.finalState = finalState;
    }

    public boolean isFinalState() {
      return finalState;
    }
  }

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
    .withTransition(Stage.DEPOSIT_HELD, Stage.DEPOSIT_RELEASED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_HELD, Stage.DEPOSIT_REFUSED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.SWEEP_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.SWEEP_FAILED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.AWAITING_APPROVAL, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_REFUSED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_REFUSED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_REFUSED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_REFUSED, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.SWEEP_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.SWEEP_FAILED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_TRIGGERED, Stage.SWEEP_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_TRIGGERED, Stage.SWEEP_FAILED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_FAILED, Stage.SWEEP_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_POSTING_FAILED, Stage.DEPOSIT_POSTING_TRIGGERED, Exchange::postingRequested)
    .withTransition(Stage.DEPOSIT_SCREENING_FAILED, Stage.DEPOSIT_SCREENING_TRIGGERED, Exchange::screeningRequested)
    .withTransition(Stage.SWEEP_FAILED, Stage.SWEEP_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_FAILED, Stage.AWAITING_APPROVAL, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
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
    .withTransition(Stage.REFUND_POSTING_FAILED, Stage.REFUND_POSTING_TRIGGERED, Exchange::refundPostingRequested)
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_FAILED, Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_FAILED, Stage.HOLDING_REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_UNAVAILABLE, StateMachine.noAction())
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_FAILED, StateMachine.noAction())
    .withTransition(Stage.SWEEP_FAILED, Stage.SWEEP_FAILED, StateMachine.noAction())
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.HOLDING_MOVE_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.HOLDING_MOVE_FAILED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_TRIGGERED, Stage.HOLDING_MOVE_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_TRIGGERED, Stage.HOLDING_MOVE_FAILED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.HOLDING_MOVE_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.HOLDING_MOVE_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.REFUND_ADDRESS_MISSING, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.UNAPPROVED_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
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
    .withTransition(Stage.VENUE_CREDIT_FAILED, Stage.VENUE_CREDIT_TRIGGERED, Exchange::venueCreditRequested)
    .withTransition(Stage.SWEEP_POSTING_FAILED, Stage.SWEEP_POSTING_TRIGGERED, Exchange::sweepPostingRequested)
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.VENUE_ORDER_TRIGGERED, Exchange::venueOrderRequested)
    .withTransition(Stage.VENUE_ORDER_POSTING_FAILED, Stage.VENUE_ORDER_POSTING_TRIGGERED,
      Exchange::venueOrderPostingRequested)
    .withTransition(Stage.PAYOUT_FAILED, Stage.PAYOUT_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.VENUE_RETURN_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.VENUE_RETURN_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_ADDRESS_MISSING, Stage.VENUE_RETURN_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_TRIGGERED, Stage.VENUE_RETURN_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_TRIGGERED, Stage.VENUE_RETURN_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_FAILED, Stage.VENUE_RETURN_COMPLETED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_FAILED, Stage.VENUE_RETURN_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_COMPLETED, Stage.VENUE_RETURN_POSTING_TRIGGERED,
      Exchange::venueReturnPostingRequested)
    .withTransition(Stage.VENUE_RETURN_POSTING_TRIGGERED, Stage.VENUE_RETURN_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_POSTING_TRIGGERED, Stage.VENUE_RETURN_POSTING_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_POSTING_FAILED, Stage.VENUE_RETURN_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.DEPOSIT_RELEASED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_REFUSED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.DEPOSIT_SCREENING_COMPLETED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.SWEEP_FAILED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.AWAITING_APPROVAL, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_ADDRESS_MISSING, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_MOVE_FAILED, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_COMPLETED, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.HOLDING_POSTING_FAILED, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_FAILED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_TRIGGERED, Stage.REFUND_SCREENING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_TRIGGERED, Stage.REFUND_SCREENING_FAILED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_TRIGGERED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_FAILED, Stage.REFUND_SCREENING_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_FAILED, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_FAILED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.REFUND_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.UNAPPROVED_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.HOLDING_REFUND_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.REFUND_UNAVAILABLE, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.REFUND_FAILED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_ADDRESS_MISSING, Stage.REFUND_SCREENING_TRIGGERED, StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_FAILED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.REFUND_SCREENING_COMPLETED, Stage.VENUE_RETURN_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.PAYOUT_FAILED, Stage.VENUE_SELL_BACK_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_ORDER_FAILED, Stage.VENUE_SELL_BACK_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.PAYOUT_FAILED, Stage.VENUE_RETURN_ADDRESS_MISSING, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_ADDRESS_MISSING, Stage.VENUE_SELL_BACK_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_SELL_BACK_TRIGGERED, Stage.VENUE_SELL_BACK_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_TRIGGERED, Stage.VENUE_SELL_BACK_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_FAILED, Stage.VENUE_SELL_BACK_COMPLETED, StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_FAILED, Stage.VENUE_SELL_BACK_TRIGGERED, Exchange::venueOrderRequested)
    .withTransition(Stage.VENUE_SELL_BACK_COMPLETED, Stage.VENUE_SELL_BACK_POSTING_TRIGGERED,
      Exchange::sellBackPostingRequested)
    .withTransition(Stage.VENUE_SELL_BACK_COMPLETED, Stage.VENUE_SELL_BACK_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_TRIGGERED, Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_TRIGGERED, Stage.VENUE_SELL_BACK_POSTING_FAILED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_FAILED, Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_FAILED, Stage.VENUE_SELL_BACK_POSTING_TRIGGERED,
      Exchange::sellBackPostingRequested)
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Stage.VENUE_SELL_BACK_FAILED, StateMachine.noAction())
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Stage.VENUE_RETURN_SHORTFALL_TRIGGERED,
      Exchange::shortfallWriteOffDue)
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED,
      Exchange::surplusPostingRequested)
    .withTransition(Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Stage.REFUND_SCREENING_TRIGGERED,
      Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_SHORTFALL_TRIGGERED, Stage.VENUE_RETURN_SHORTFALL_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_SHORTFALL_TRIGGERED, Stage.VENUE_RETURN_SHORTFALL_FAILED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_SHORTFALL_FAILED, Stage.VENUE_RETURN_SHORTFALL_TRIGGERED,
      Exchange::shortfallWriteOffDue)
    .withTransition(Stage.VENUE_RETURN_SHORTFALL_COMPLETED, Stage.REFUND_SCREENING_TRIGGERED, Exchange::statusChanged)
    .withTransition(Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED, Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
      StateMachine.noAction())
    .withTransition(Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED, Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED,
      Exchange::surplusPostingRequested)
    .withTransition(Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED, Stage.REFUND_SCREENING_TRIGGERED,
      Exchange::statusChanged)
    .withTransition(Stage.AWAITING_DEPOSIT, Stage.EXPIRED, Exchange::statusChanged)
    .withTransition(Stage.EXPIRED, Stage.DEPOSIT_CONFIRMING, Exchange::statusChanged)
    .build();

  static final int VENUE_WITHDRAWAL_DECIMALS = 8;
  static final Set<Stage> LATE_CLAIM_STAGES = Set.of(Stage.HOLDING_MOVE_TRIGGERED, Stage.HOLDING_MOVE_COMPLETED,
    Stage.HOLDING_POSTING_TRIGGERED, Stage.HOLDING_POSTING_COMPLETED, Stage.HOLDING_POSTING_FAILED);

  private static final Set<Stage> RESTARTING_STOPS = Set.of(Stage.SWEEP_FAILED, Stage.REFUND_FAILED);
  static final Set<Stage> RETRY_STAGES = Set.of(Stage.DEPOSIT_POSTING_FAILED, Stage.DEPOSIT_SCREENING_FAILED,
    Stage.SWEEP_FAILED, Stage.HOLDING_MOVE_FAILED, Stage.REFUND_FAILED, Stage.REFUND_POSTING_FAILED,
    Stage.VENUE_CREDIT_FAILED, Stage.SWEEP_POSTING_FAILED, Stage.VENUE_ORDER_FAILED, Stage.VENUE_ORDER_POSTING_FAILED,
    Stage.PAYOUT_FAILED, Stage.VENUE_RETURN_FAILED, Stage.REFUND_SCREENING_FAILED, Stage.VENUE_SELL_BACK_FAILED,
    Stage.VENUE_SELL_BACK_POSTING_FAILED, Stage.VENUE_RETURN_SHORTFALL_FAILED,
    Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED);
  static final String SHORTFALL_REASON = "Converted deposit returned for less than it was swept";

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
    refusedPostings = List.copyOf(Objects.requireNonNull(refusedPostings, "refusedPostings"));
    recoveries = List.copyOf(Objects.requireNonNull(recoveries, "recoveries"));
    heldRefundAddressOrders = List.copyOf(Objects.requireNonNull(heldRefundAddressOrders,
      "heldRefundAddressOrders"));
    depositCandidates = List.copyOf(Objects.requireNonNull(depositCandidates, "depositCandidates"));
    extraDeposits = List.copyOf(Objects.requireNonNull(extraDeposits, "extraDeposits"));
    stageHistory = List.copyOf(Objects.requireNonNull(stageHistory, "stageHistory"));
    if (stageHistory.isEmpty()) {
      throw new IllegalArgumentException("An Exchange has at least one Stage");
    }
  }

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
      .refusedPostings(List.of())
      .recoveries(List.of())
      .venueReturn(null)
      .heldRefundAddress(null)
      .heldRefundAddressOrders(List.of())
      .depositCandidates(List.of())
      .extraDeposits(List.of())
      .creationIpKey(created.creationIpKey())
      .createdAt(now)
      .stageHistory(List.of(StageHistory.newStage(Stage.AWAITING_DEPOSIT, now)))
      .build();
    return new ExchangeChangeResult(exchange, new ExchangeCreated(exchange.publicId(), exchange.depositDeadline()));
  }

  public List<Function<Exchange, ExchangeChangeResult>> depositSteps(SeenDeposit seen, RequiredConfirmations required,
    ExtraDepositMinimums minimums, Clock clock) {
    return switch (fitOf(seen)) {
      case FITS -> ownDepositSteps(seen, required, minimums, clock);
      case CANDIDATE -> candidateSteps(seen);
      case EXTRA_DEPOSIT -> extraDepositSteps(seen, required, minimums, clock);
      case NOT_NEWER, ALREADY_CONFIRMED -> List.of();
    };
  }

  private List<Function<Exchange, ExchangeChangeResult>> ownDepositSteps(SeenDeposit seen,
    RequiredConfirmations required, ExtraDepositMinimums minimums, Clock clock) {
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    var needed = deposit == null ? required.of(seen.amount().asset()) : deposit.requiredConfirmations();
    if (deposit == null) {
      steps.add(exchange -> exchange.recordDeposit(seen, required, clock));
    } else {
      steps.add(exchange -> exchange.raiseConfirmations(seen));
    }
    if (seen.confirmations() >= needed) {
      steps.add(exchange -> exchange.confirmDeposit(clock));
      var others = depositCandidates.stream().filter(candidate -> !candidate.transferId().equals(seen.transferId()))
        .toList();
      steps.addAll(openedSteps(others, required, minimums, clock));
    }
    return List.copyOf(steps);
  }

  private List<Function<Exchange, ExchangeChangeResult>> candidateSteps(SeenDeposit seen) {
    var known = candidateOf(seen.transferId());
    if (known.isPresent() && seen.confirmations() <= known.get().confirmations()) {
      return List.of();
    }
    return List.of(exchange -> exchange.withCandidate(seen));
  }

  private ExchangeChangeResult withCandidate(SeenDeposit seen) {
    var kept = new ArrayList<SeenDeposit>();
    depositCandidates.stream().filter(candidate -> !candidate.transferId().equals(seen.transferId()))
      .forEach(kept::add);
    kept.add(seen);
    return new ExchangeChangeResult(toBuilder().depositCandidates(kept).build(), null);
  }

  public Optional<SeenDeposit> candidateOf(String transferId) {
    return depositCandidates.stream().filter(candidate -> candidate.transferId().equals(transferId)).findFirst();
  }

  private Exchange withoutCandidate(String transferId) {
    return toBuilder().depositCandidates(depositCandidates.stream()
      .filter(candidate -> !candidate.transferId().equals(transferId)).toList()).build();
  }

  private List<Function<Exchange, ExchangeChangeResult>> openedSteps(List<SeenDeposit> seen,
    RequiredConfirmations required, ExtraDepositMinimums minimums, Clock clock) {
    if (seen.isEmpty()) {
      return List.of();
    }
    var before = status();
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    for (var each : seen) {
      steps.add(exchange -> exchange.withoutCandidate(each.transferId()).opened(each, required, minimums, clock));
    }
    steps.add(exchange -> exchange.overlayChanged(before, clock));
    return List.copyOf(steps);
  }

  private ExchangeChangeResult opened(SeenDeposit seen, RequiredConfirmations required, ExtraDepositMinimums minimums,
    Clock clock) {
    var record = ExtraDeposit.firstSeen(publicId, depositAddress, seen, extraDepositKindOf(seen), required, minimums,
      clock);
    var added = new ArrayList<>(extraDeposits);
    added.add(record);
    return new ExchangeChangeResult(toBuilder().extraDeposits(added).build(),
      new ExtraDepositChanged(publicId, seen.transferId()));
  }

  private List<Function<Exchange, ExchangeChangeResult>> extraDepositSteps(SeenDeposit seen,
    RequiredConfirmations required, ExtraDepositMinimums minimums, Clock clock) {
    var known = extraDepositOf(seen.transferId());
    if (known.isEmpty()) {
      return openedSteps(List.of(seen), required, minimums, clock);
    }
    return onExtraDeposit(seen.transferId(), known.get().reportedSteps(seen, clock), !known.get().wasClosed(), null,
      clock);
  }

  private ExtraDeposit.Kind extraDepositKindOf(SeenDeposit seen) {
    return seen.amount().asset() != pair.send() || isInProgress()
      ? ExtraDeposit.Kind.IRREGULAR
      : ExtraDeposit.Kind.COOLDOWN;
  }

  public List<Function<Exchange, ExchangeChangeResult>> dropExtraDepositSteps(String transferId, Clock clock) {
    var known = extraDepositOf(transferId);
    if (known.isEmpty()) {
      return List.of();
    }
    return onExtraDeposit(transferId, known.get().droppedSteps(clock), !known.get().wasClosed(), null, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> extraDepositDueSteps(String transferId,
    AddressCooldown cooldown, Clock clock) {
    return onExtraDeposit(transferId, requireExtraDeposit(transferId).dueSteps(refundAddress, clock), false,
      cooldown, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> extraDepositPostedSteps(String transferId, String reference,
    PostingOutcome outcome, AddressCooldown cooldown, Clock clock) {
    return onExtraDeposit(transferId, requireExtraDeposit(transferId).postedSteps(reference, outcome, clock), false,
      cooldown, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> extraDepositTransferSteps(String transferId,
    String reference, TransferResult result, Clock clock) {
    return onExtraDeposit(transferId, requireExtraDeposit(transferId).transferSteps(reference, result, clock), false,
      null, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> extraDepositScreenedSteps(String transferId,
    String reference, ScreeningDecision decision, RefundFeeQuote fee, AddressCooldown cooldown, Clock clock) {
    return onExtraDeposit(transferId, requireExtraDeposit(transferId).screenedSteps(reference, decision,
      refundAddress, fee, clock), false, cooldown, clock);
  }

  public ExchangeChangeResult extraDepositTimedOut(String transferId, String reference) {
    return withExtraDeposit(requireExtraDeposit(transferId).timedOut(reference).deposit(), null);
  }

  public ExchangeChangeResult orderExtraDeposit(UUID depositId, ExtraDepositOrder order, Clock clock) {
    var record = extraDepositById(depositId)
      .orElseThrow(() -> new IllegalArgumentException("Exchange %s has no extra deposit %s".formatted(publicId,
        depositId)));
    if (record.isReplayOf(order)) {
      return new ExchangeChangeResult(this, null);
    }
    return withExtraDeposit(record.ordered(order, cooldownEnded(clock.instant())), record.wasClosed()
      ? null
      : new ExtraDepositChanged(publicId, record.transferId()));
  }

  private boolean cooldownEnded(Instant now) {
    var cooldown = depositAddressCooldown;
    return cooldown != null && !now.isBefore(cooldown.endsAt());
  }

  public List<Function<Exchange, ExchangeChangeResult>> closedExtraDepositDueSteps(UUID depositId, Clock clock) {
    var record = extraDepositById(depositId).filter(ExtraDeposit::wasClosed);
    if (record.isEmpty()) {
      return List.of();
    }
    return onExtraDeposit(record.get().transferId(), record.get().dueSteps(refundAddress, clock), false,
      null, clock);
  }

  private List<Function<Exchange, ExchangeChangeResult>> onExtraDeposit(String transferId,
    List<Function<ExtraDeposit, ExtraDepositChange>> recordSteps, boolean signal, @Nullable AddressCooldown cooldown,
    Clock clock) {
    if (recordSteps.isEmpty()) {
      return List.of();
    }
    var before = status();
    var restartedBefore = requireExtraDeposit(transferId).restartsTheCooldown();
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    for (var recordStep : recordSteps) {
      steps.add(exchange -> {
        var change = recordStep.apply(exchange.requireExtraDeposit(transferId));
        return exchange.withExtraDeposit(change.deposit(), change.event());
      });
    }
    steps.add(exchange -> exchange.overlayChanged(before, clock));
    if (cooldown != null && !restartedBefore) {
      steps.add(exchange -> exchange.cooldownRestartedBy(transferId, cooldown, clock));
    }
    steps.add(exchange -> exchange.canReleaseHeldAddress(clock.instant())
      ? exchange.releaseHeldAddress(clock)
      : new ExchangeChangeResult(exchange, null));
    if (signal) {
      steps.add(exchange -> new ExchangeChangeResult(exchange, new ExtraDepositChanged(publicId, transferId)));
    }
    return List.copyOf(steps);
  }

  private ExchangeChangeResult cooldownRestartedBy(String transferId, AddressCooldown cooldown, Clock clock) {
    var started = depositAddressCooldown;
    if (started == null || started.isReleased() || !requireExtraDeposit(transferId).restartsTheCooldown()) {
      return new ExchangeChangeResult(this, null);
    }
    var restartedEnd = clock.instant().plus(cooldown.duration());
    if (!restartedEnd.isAfter(started.endsAt())) {
      return new ExchangeChangeResult(this, null);
    }
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(started.restartedUntil(restartedEnd)).build(),
      null);
  }

  private ExchangeChangeResult withExtraDeposit(ExtraDeposit changed, @Nullable StateChangedEvent event) {
    var updated = extraDeposits.stream()
      .map(each -> each.transferId().equals(changed.transferId()) ? changed : each).toList();
    return new ExchangeChangeResult(toBuilder().extraDeposits(updated).build(), event);
  }

  private ExchangeChangeResult overlayChanged(Status before, Clock clock) {
    var now = status();
    if (now == before) {
      return new ExchangeChangeResult(this, null);
    }
    return new ExchangeChangeResult(this, new ExchangeStatusChanged(publicId, now,
      clock.instant().truncatedTo(ChronoUnit.MICROS)));
  }

  public Optional<ExtraDeposit> extraDepositOf(String transferId) {
    return extraDeposits.stream().filter(each -> each.transferId().equals(transferId)).findFirst();
  }

  public Optional<ExtraDeposit> extraDepositById(UUID depositId) {
    return extraDeposits.stream().filter(each -> each.publicId().equals(depositId)).findFirst();
  }

  public Optional<ExtraDeposit> extraDepositByReference(String reference) {
    var hash = ExtraDeposit.referenceHashIn(reference);
    if (hash.isEmpty() || !reference.startsWith(publicId + ":")) {
      return Optional.empty();
    }
    return extraDeposits.stream().filter(each -> each.referenceHash().equals(hash.get())).findFirst();
  }

  public ExtraDeposit requireExtraDeposit(String transferId) {
    return extraDepositOf(transferId).orElseThrow(() -> new IllegalStateException(
      "Exchange %s has no extra deposit of transfer %s".formatted(publicId, transferId)));
  }

  public int openExtraDeposits() {
    return (int) extraDeposits.stream().filter(ExtraDeposit::countsAsOpen).count();
  }

  public int overlaidExtraDeposits() {
    return (int) extraDeposits.stream().filter(each -> each.countsAsOpen() || each.underReview()).count();
  }

  public int refundPendingExtraDeposits() {
    return (int) extraDeposits.stream().filter(ExtraDeposit::refundPending).count();
  }

  public boolean lateClaim() {
    return LATE_CLAIM_STAGES.contains(getCurrentState())
      || extraDeposits.stream().anyMatch(deposit -> deposit.moveRequested() && !deposit.isSettled());
  }

  private boolean anExtraDepositCanBeToldOfARefundAddress() {
    return extraDeposits.stream().anyMatch(each -> each.canBeToldOfRefundAddress(refundAddress != null));
  }

  public List<StateChangedEvent> extraDepositsToldOfRefundAddress(Exchange after) {
    var given = after.refundAddress();
    if (given == null || given.equals(refundAddress)) {
      return List.of();
    }
    var wasMissing = refundAddress == null;
    return extraDeposits.stream()
      .filter(each -> (wasMissing && each.canBeToldOfRefundAddress(false)) || each.screensRefundAddress())
      .<StateChangedEvent>map(each -> new ExtraDepositChanged(publicId, each.transferId())).toList();
  }

  public List<Function<Exchange, ExchangeChangeResult>> extraDepositHoldingMoveSteps(String transferId,
    RefundFeeQuote fee, AddressCooldown cooldown, Clock clock) {
    return onExtraDeposit(transferId, requireExtraDeposit(transferId).holdingMoveSteps(refundAddress, fee, clock),
      false, cooldown, clock);
  }

  public Optional<ExtraDeposit> cooldownDepositOf(String transferId) {
    return extraDepositOf(transferId).filter(each -> each.kind() == ExtraDeposit.Kind.COOLDOWN);
  }

  public boolean usesExtraDepositKey(String idempotencyKey) {
    return extraDeposits.stream().anyMatch(each -> each.usesKey(idempotencyKey));
  }

  public List<Function<Exchange, ExchangeChangeResult>> reviewCooldownDepositSteps(String transferId,
    CooldownReviewAction action, Clock clock) {
    var record = cooldownDepositOf(transferId).orElseThrow(() -> new IllegalArgumentException(
      "Exchange %s has no cooldown deposit of transfer %s".formatted(publicId, transferId)));
    return onExtraDeposit(transferId, record.reviewedSteps(action, clock), true, null, clock);
  }

  public boolean cooldownEndMovedByADeposit() {
    return extraDeposits.stream().anyMatch(ExtraDeposit::restartsTheCooldown);
  }

  public Optional<ExtraDeposit> firstExtraDepositKeepingTheAddress() {
    return extraDeposits.stream().filter(ExtraDeposit::keepsTheAddress).findFirst();
  }

  public ExtraDepositStep extraDepositStep(String transferId, PostingTimeout postingTimeout,
    RefundTimeout refundTimeout, ScreeningTimeout screeningTimeout, HoldingMoveDelay holdingMoveDelay) {
    var record = requireExtraDeposit(transferId);
    if (record.isSettled()) {
      var cooldown = depositAddressCooldown;
      return record.restartsTheCooldown() && cooldown != null && !cooldown.isReleased()
        ? ExtraDepositStep.settledReleasingAt(cooldown.endsAt())
        : ExtraDepositStep.SETTLED;
    }
    return record.awaitedStep()
      .map(step -> ExtraDepositStep.waitingFor(new ResultWait(record.referenceOf(step), switch (step.kind()) {
        case POSTING -> postingTimeout.duration();
        case TRANSFER -> refundTimeout.duration();
        case SCREENING -> screeningTimeout.duration();
      })))
      .orElseGet(() -> wakeUpOf(record, holdingMoveDelay));
  }

  private ExtraDepositStep wakeUpOf(ExtraDeposit record, HoldingMoveDelay holdingMoveDelay) {
    var moveDue = refundAddress == null
      ? record.holdingMoveDueAt(holdingMoveDelay.duration())
      : Optional.<Instant>empty();
    if (moveDue.isPresent()) {
      return ExtraDepositStep.waitingUntil(moveDue.get());
    }
    var cooldown = depositAddressCooldown;
    if (record.movedToHolding() && cooldown != null && !cooldown.isReleased()
      && firstExtraDepositKeepingTheAddress().isEmpty()
      && (!cooldown.isHeld() || record.transferId().equals(cooldown.heldBy()))) {
      return ExtraDepositStep.waitingUntil(cooldown.endsAt());
    }
    return ExtraDepositStep.WAITING_FOR_A_CHANGE;
  }

  public ExchangeChangeResult releaseAddressAfterCooldown(Instant releaseAt, Clock clock) {
    var cooldown = depositAddressCooldown;
    if (cooldown == null || cooldown.isReleased() || cooldown.endsAt().isAfter(releaseAt)) {
      return new ExchangeChangeResult(this, null);
    }
    var now = clock.instant();
    if (now.isBefore(cooldown.endsAt())) {
      throw new ExchangeStateMachineException(this, "release its Deposit Address before the cooldown's end");
    }
    if (cooldown.isHeld() && extraDepositOf(Objects.requireNonNull(cooldown.heldBy())).isEmpty()) {
      return new ExchangeChangeResult(this, null);
    }
    var keeping = firstExtraDepositKeepingTheAddress();
    if (keeping.isPresent()) {
      return cooldown.isHeld() ? new ExchangeChangeResult(this, null) : holdAddress(keeping.get().transferId(), clock);
    }
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(cooldown.released(now)).build(),
      new DepositAddressReleaseRequested(publicId));
  }

  public boolean canReleaseHeldAddress(Instant now) {
    var cooldown = depositAddressCooldown;
    return cooldown != null && cooldown.isHeld() && !cooldown.isReleased() && !now.isBefore(cooldown.endsAt())
      && firstExtraDepositKeepingTheAddress().isEmpty()
      && extraDepositOf(Objects.requireNonNull(cooldown.heldBy())).isPresent();
  }

  public ExchangeChangeResult releaseHeldAddress(Clock clock) {
    var now = clock.instant();
    if (!canReleaseHeldAddress(now)) {
      throw new ExchangeStateMachineException(this, "release the Deposit Address held for an extra deposit");
    }
    var cooldown = Objects.requireNonNull(depositAddressCooldown);
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(cooldown.released(now)).build(),
      new DepositAddressReleaseRequested(publicId));
  }

  public List<Function<Exchange, ExchangeChangeResult>> expirySteps(Clock clock) {
    if (getCurrentState() != Stage.AWAITING_DEPOSIT) {
      return List.of();
    }
    return List.of(exchange -> exchange.expire(clock));
  }

  public ExchangeChangeResult expire(Clock clock) {
    return releasedFromWaitingCap().changeStage(Stage.EXPIRED, clock.instant());
  }

  private Exchange releasedFromWaitingCap() {
    return toBuilder().creationIpKey(null).build();
  }

  public Instant lateDepositDeadline(LateDepositWindow window) {
    return depositDeadline.plus(window.duration());
  }

  public ExchangeChangeResult recordDeposit(SeenDeposit seen, RequiredConfirmations required, Clock clock) {
    var recorded = withoutCandidate(seen.transferId()).toBuilder().deposit(Deposit.firstSeen(seen, required)).build()
      .releasedFromWaitingCap();
    return recorded.changeStage(Stage.DEPOSIT_CONFIRMING, clock.instant());
  }

  public ExchangeChangeResult raiseConfirmations(SeenDeposit seen) {
    if (deposit == null) {
      throw new IllegalStateException("Exchange %s has no deposit".formatted(publicId));
    }
    return new ExchangeChangeResult(toBuilder().deposit(deposit.withConfirmations(seen.confirmations())).build(),
      null);
  }

  public ExchangeChangeResult confirmDeposit(Clock clock) {
    if (deposit == null || !deposit.isConfirmed()) {
      throw new IllegalStateException("Exchange %s has no deposit with its confirmations".formatted(publicId));
    }
    return changeStage(Stage.DEPOSIT_CONFIRMED, clock.instant());
  }

  public DepositFit fitOf(SeenDeposit seen) {
    if (extraDepositOf(seen.transferId()).isPresent() || seen.amount().asset() != pair.send()) {
      return DepositFit.EXTRA_DEPOSIT;
    }
    if (deposit != null && !deposit.transferId().equals(seen.transferId())) {
      if (!deposit.isConfirmed()) {
        return DepositFit.CANDIDATE;
      }
      return DepositFit.EXTRA_DEPOSIT;
    }
    return switch (getCurrentState()) {
      case AWAITING_DEPOSIT -> DepositFit.FITS;
      case EXPIRED -> depositAddressCooldown == null ? DepositFit.FITS : DepositFit.EXTRA_DEPOSIT;
      case DEPOSIT_CONFIRMING -> seen.confirmations() > Objects.requireNonNull(deposit).confirmations()
        ? DepositFit.FITS
        : DepositFit.NOT_NEWER;
      case DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED,
        DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD,
        DEPOSIT_RELEASED, DEPOSIT_REFUSED, SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED,
        VENUE_CREDIT_COMPLETED,
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED,
        VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED,
        VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED,
        PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED,
        REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE,
        REFUND_ADDRESS_MISSING, AWAITING_APPROVAL, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED,
        HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED,
        HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED, VENUE_RETURN_ADDRESS_MISSING, VENUE_RETURN_TRIGGERED,
        VENUE_RETURN_COMPLETED, VENUE_RETURN_FAILED, VENUE_RETURN_POSTING_TRIGGERED, VENUE_RETURN_POSTING_COMPLETED,
        VENUE_RETURN_POSTING_FAILED, REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_COMPLETED,
        REFUND_SCREENING_FAILED, VENUE_SELL_BACK_TRIGGERED, VENUE_SELL_BACK_COMPLETED, VENUE_SELL_BACK_FAILED,
        VENUE_SELL_BACK_POSTING_TRIGGERED, VENUE_SELL_BACK_POSTING_COMPLETED, VENUE_SELL_BACK_POSTING_FAILED,
        VENUE_RETURN_SHORTFALL_TRIGGERED, VENUE_RETURN_SHORTFALL_COMPLETED, VENUE_RETURN_SHORTFALL_FAILED,
        VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
        VENUE_RETURN_SURPLUS_POSTING_FAILED -> DepositFit.ALREADY_CONFIRMED;
    };
  }

  public boolean isInProgress() {
    return switch (ownStatus()) {
      case CONFIRMING, EXCHANGING, SENDING, AWAITING_APPROVAL, VERIFYING, FAILED, REFUND_PENDING -> true;
      case WAITING, FINISHED, REFUNDED, EXPIRED -> false;
    };
  }

  public DropFit dropFitOf(String transferId) {
    if (deposit == null || !deposit.transferId().equals(transferId)) {
      return DropFit.NOT_RECORDED;
    }
    return getCurrentState() == Stage.DEPOSIT_CONFIRMING ? DropFit.RETURNS_TO_WAITING : DropFit.AFTER_CONFIRMATION;
  }

  public List<Function<Exchange, ExchangeChangeResult>> dropSteps(String transferId, Clock clock) {
    if (candidateOf(transferId).isPresent()) {
      return List.of(exchange -> new ExchangeChangeResult(exchange.withoutCandidate(transferId), null));
    }
    if (dropFitOf(transferId) != DropFit.RETURNS_TO_WAITING) {
      return List.of();
    }
    return List.of(exchange -> exchange.returnToWaiting(clock));
  }

  public ExchangeChangeResult returnToWaiting(Clock clock) {
    return toBuilder().deposit(null).build().changeStage(Stage.AWAITING_DEPOSIT, clock.instant());
  }

  public DepositProgress depositProgress() {
    return switch (getCurrentState()) {
      case AWAITING_DEPOSIT, EXPIRED -> DepositProgress.WAITING;
      case DEPOSIT_CONFIRMING -> DepositProgress.CONFIRMING;
      case DEPOSIT_CONFIRMED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED,
        DEPOSIT_SCREENING_TRIGGERED, DEPOSIT_SCREENING_COMPLETED, DEPOSIT_SCREENING_FAILED, DEPOSIT_HELD,
        DEPOSIT_RELEASED, DEPOSIT_REFUSED, SWEEP_TRIGGERED, SWEEP_COMPLETED, SWEEP_FAILED, VENUE_CREDIT_TRIGGERED,
        VENUE_CREDIT_COMPLETED,
        VENUE_CREDIT_FAILED, SWEEP_POSTING_TRIGGERED, SWEEP_POSTING_COMPLETED, SWEEP_POSTING_FAILED,
        VENUE_ORDER_TRIGGERED, VENUE_ORDER_COMPLETED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_TRIGGERED,
        VENUE_ORDER_POSTING_COMPLETED, VENUE_ORDER_POSTING_FAILED, PAYOUT_TRIGGERED, PAYOUT_COMPLETED, PAYOUT_FAILED,
        PAYOUT_POSTING_TRIGGERED, PAYOUT_POSTING_COMPLETED, PAYOUT_POSTING_FAILED, REFUND_TRIGGERED, REFUND_COMPLETED,
        REFUND_FAILED, REFUND_POSTING_TRIGGERED, REFUND_POSTING_COMPLETED, REFUND_POSTING_FAILED, REFUND_UNAVAILABLE,
        REFUND_ADDRESS_MISSING, AWAITING_APPROVAL, UNAPPROVED_REFUND_TRIGGERED, HOLDING_MOVE_TRIGGERED,
        HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED,
        HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED, VENUE_RETURN_ADDRESS_MISSING, VENUE_RETURN_TRIGGERED,
        VENUE_RETURN_COMPLETED, VENUE_RETURN_FAILED, VENUE_RETURN_POSTING_TRIGGERED, VENUE_RETURN_POSTING_COMPLETED,
        VENUE_RETURN_POSTING_FAILED, REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_COMPLETED,
        REFUND_SCREENING_FAILED, VENUE_SELL_BACK_TRIGGERED, VENUE_SELL_BACK_COMPLETED, VENUE_SELL_BACK_FAILED,
        VENUE_SELL_BACK_POSTING_TRIGGERED, VENUE_SELL_BACK_POSTING_COMPLETED, VENUE_SELL_BACK_POSTING_FAILED,
        VENUE_RETURN_SHORTFALL_TRIGGERED, VENUE_RETURN_SHORTFALL_COMPLETED, VENUE_RETURN_SHORTFALL_FAILED,
        VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
        VENUE_RETURN_SURPLUS_POSTING_FAILED -> DepositProgress.CONFIRMED;
    };
  }

  public ExchangeChangeResult requestPosting(Clock clock) {
    return changeStage(Stage.DEPOSIT_POSTING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> postingSteps(PostingOutcome outcome, Clock clock) {
    return postingSteps(depositPostingReference(), outcome, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> postingSteps(String reference, PostingOutcome outcome,
    Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.DEPOSIT_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && awaitsPosting() && refusesCurrent(reference,
      depositPostingReference())) {
      return getCurrentState() == Stage.DEPOSIT_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  public String depositPostingReference() {
    return attemptReference(referenceOf(Stage.DEPOSIT_POSTING_TRIGGERED));
  }

  public ExchangeChangeResult failPosting(Clock clock) {
    return changeStage(Stage.DEPOSIT_POSTING_FAILED, clock.instant());
  }

  public boolean awaitsPosting() {
    var stage = getCurrentState();
    return stage == Stage.DEPOSIT_POSTING_TRIGGERED || stage == Stage.DEPOSIT_POSTING_FAILED;
  }

  public ExchangeChangeResult requestScreening(Clock clock) {
    return changeStage(Stage.DEPOSIT_SCREENING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> screeningSteps(ScreeningDecision decision, Clock clock) {
    if (!awaitsScreening()) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    steps.add(exchange -> exchange.changeStage(Stage.DEPOSIT_SCREENING_COMPLETED, clock.instant()));
    var heldForOperatorReview = decision != ScreeningDecision.PROCEED;
    if (heldForOperatorReview) {
      steps.add(exchange -> exchange.changeStage(Stage.DEPOSIT_HELD, clock.instant()));
    }
    return List.copyOf(steps);
  }

  public ExchangeChangeResult failScreening(Clock clock) {
    return changeStage(Stage.DEPOSIT_SCREENING_FAILED, clock.instant());
  }

  public boolean awaitsScreening() {
    var stage = getCurrentState();
    return stage == Stage.DEPOSIT_SCREENING_TRIGGERED || stage == Stage.DEPOSIT_SCREENING_FAILED;
  }

  public boolean awaitsReview() {
    return getCurrentState() == Stage.DEPOSIT_HELD;
  }

  public boolean reviewDecidedWith(ReviewOrder order) {
    if (review == null || !review.idempotencyKey().equals(order.idempotencyKey())) {
      return false;
    }
    if (review.outcome() != order.outcome() || !review.reason().equals(order.reason())) {
      throw IdempotencyException.reviewKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public ExchangeChangeResult decideReview(ReviewOrder order, Clock clock) {
    Objects.requireNonNull(order, "order");
    if (!awaitsReview()) {
      throw ReviewNotOpenException.of(publicId);
    }
    var now = clock.instant();
    var decided = toBuilder().review(Review.decided(order, now)).build().changeStage(order.outcome().stage(), now);
    return new ExchangeChangeResult(decided.exchange(), new ReviewDecided(publicId));
  }

  public ReviewOutcome reviewOutcome() {
    if (review == null) {
      throw new IllegalStateException("Exchange %s has no review decision".formatted(publicId));
    }
    return review.outcome();
  }

  public List<Function<Exchange, ExchangeChangeResult>> sweepSteps(String fundingAddress, Clock clock) {
    return List.of(exchange -> exchange.changeStage(Stage.SWEEP_TRIGGERED, clock.instant()),
      exchange -> exchange.recordSweep(fundingAddress));
  }

  public ExchangeChangeResult recordSweep(String fundingAddress) {
    if (getCurrentState() != Stage.SWEEP_TRIGGERED || sweep != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its sweep to be recorded".formatted(publicId));
    }
    var reference = referenceOf(Stage.SWEEP_TRIGGERED);
    var amount = confirmedDeposit().amount();
    var recorded = toBuilder().sweep(SweepTransfer.requested(reference, amount, fundingAddress)).build();
    return new ExchangeChangeResult(recorded, new SweepRequested(publicId, reference, amount, fundingAddress));
  }

  public List<Function<Exchange, ExchangeChangeResult>> sweepResultSteps(TransferResult result, Clock clock) {
    if (!awaitsSweep()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleSweep(result, clock));
  }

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

  public ExchangeChangeResult failSweepRequest(Clock clock) {
    return changeStage(Stage.SWEEP_FAILED, clock.instant());
  }

  public ExchangeChangeResult failSweep(Clock clock) {
    return changeStage(Stage.SWEEP_FAILED, clock.instant());
  }

  public boolean awaitsSweep() {
    var stage = getCurrentState();
    return sweep != null && sweep.state() == TransferState.REQUESTED
      && (stage == Stage.SWEEP_TRIGGERED || stage == Stage.SWEEP_FAILED);
  }

  public ExchangeChangeResult requestVenueCredit(Clock clock) {
    return changeStage(Stage.VENUE_CREDIT_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueCreditSteps(Clock clock) {
    if (!awaitsVenueCredit()) {
      return List.of();
    }
    return List.of(exchange -> exchange.changeStage(Stage.VENUE_CREDIT_COMPLETED, clock.instant()));
  }

  public ExchangeChangeResult failVenueCredit(Clock clock) {
    return changeStage(Stage.VENUE_CREDIT_FAILED, clock.instant());
  }

  public boolean awaitsVenueCredit() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_CREDIT_TRIGGERED || stage == Stage.VENUE_CREDIT_FAILED;
  }

  public ExchangeChangeResult requestSweepPosting(Clock clock) {
    return changeStage(Stage.SWEEP_POSTING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> sweepPostingSteps(PostingOutcome outcome, Clock clock) {
    return sweepPostingSteps(sweepPostingReference(), outcome, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> sweepPostingSteps(String reference, PostingOutcome outcome,
    Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsSweepPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.SWEEP_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && awaitsSweepPosting() && refusesCurrent(reference,
      sweepPostingReference())) {
      return getCurrentState() == Stage.SWEEP_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failSweepPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  private boolean refusesCurrent(String reference, String current) {
    return reference.equals(current) && !refusedPostings.contains(reference);
  }

  public String sweepPostingReference() {
    return attemptReference(referenceOf(Stage.SWEEP_POSTING_TRIGGERED));
  }

  public String venueOrderPostingReference(int number) {
    return attemptReference(referenceOf(Stage.VENUE_ORDER_POSTING_TRIGGERED, number));
  }

  private String attemptReference(String firstReference) {
    var numbered = Pattern.compile(Pattern.quote(firstReference) + ":\\d+");
    var refused = refusedPostings.stream()
      .filter(reference -> reference.equals(firstReference) || numbered.matcher(reference).matches())
      .count();
    return refused == 0 ? firstReference : firstReference + ":" + (refused + 1);
  }

  public ExchangeChangeResult refusePosting(String reference) {
    var refused = new ArrayList<>(refusedPostings);
    refused.add(reference);
    return new ExchangeChangeResult(toBuilder().refusedPostings(refused).build(), null);
  }

  public ExchangeChangeResult failSweepPosting(Clock clock) {
    return changeStage(Stage.SWEEP_POSTING_FAILED, clock.instant());
  }

  public boolean awaitsSweepPosting() {
    var stage = getCurrentState();
    return stage == Stage.SWEEP_POSTING_TRIGGERED || stage == Stage.SWEEP_POSTING_FAILED;
  }

  public Optional<VenueOrder> venueOrder(int number) {
    return venueOrders.stream().filter(order -> order.number() == number).findFirst();
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueOrderSteps(int number, Clock clock) {
    var amount = nextVenueOrderAmount(number);
    var order = VenueOrder.requested(number, referenceOf(Stage.VENUE_ORDER_TRIGGERED, number), amount, pair.receive());
    return List.of(exchange -> exchange.withVenueOrder(order).changeStage(Stage.VENUE_ORDER_TRIGGERED,
      clock.instant()));
  }

  private CryptoAmount nextVenueOrderAmount(int number) {
    if (isFirstVenueOrderAfterSweep(number)) {
      return completedSweep().amount();
    }
    var previous = lastVenueOrder();
    if (number > 1 && previous != null && repricesIntoVenueOrder(previous, number)) {
      return Objects.requireNonNull(previous.tradableRemainder());
    }
    throw new IllegalStateException("Exchange %s cannot request Venue Order %d in %s".formatted(publicId, number,
      getCurrentState()));
  }

  private boolean isFirstVenueOrderAfterSweep(int number) {
    return number == 1 && venueOrders.isEmpty() && getCurrentState() == Stage.SWEEP_POSTING_COMPLETED;
  }

  private boolean repricesIntoVenueOrder(VenueOrder previous, int number) {
    return previous.number() == number - 1 && previous.state() == VenueOrderState.COMPLETED && previous.reprices()
      && isFinishedWithVenueOrder(previous);
  }

  private boolean isFinishedWithVenueOrder(VenueOrder order) {
    var stage = getCurrentState();
    return order.posts() ? stage == Stage.VENUE_ORDER_POSTING_COMPLETED : stage == Stage.VENUE_ORDER_COMPLETED;
  }

  public ExchangeChangeResult stopAtVenueOrderCap(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_FAILED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueOrderResultSteps(int number, VenueOrderResult result,
    Clock clock) {
    if (!awaitsVenueOrder(number)) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleVenueOrder(result, clock));
  }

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

  public ExchangeChangeResult failVenueOrder(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_FAILED, clock.instant());
  }

  public boolean awaitsVenueOrder(int number) {
    var last = lastVenueOrder();
    var stage = getCurrentState();
    return last != null && last.number() == number && last.state() == VenueOrderState.REQUESTED
      && (stage == Stage.VENUE_ORDER_TRIGGERED || stage == Stage.VENUE_ORDER_FAILED);
  }

  public ExchangeChangeResult requestVenueOrderPosting(int number, Clock clock) {
    var last = lastVenueOrder();
    if (last == null || last.number() != number || last.state() != VenueOrderState.COMPLETED || !last.posts()) {
      throw new IllegalStateException("Exchange %s has no Venue Order %d to record".formatted(publicId, number));
    }
    return changeStage(Stage.VENUE_ORDER_POSTING_TRIGGERED, clock.instant());
  }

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

  public List<Function<Exchange, ExchangeChangeResult>> venueOrderPostingSteps(int number, PostingOutcome outcome,
    Clock clock) {
    return venueOrderPostingSteps(number, venueOrderPostingReference(number), outcome, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueOrderPostingSteps(int number, String reference,
    PostingOutcome outcome, Clock clock) {
    var last = lastVenueOrder();
    if (last == null || last.number() != number) {
      return List.of();
    }
    if (outcome == PostingOutcome.POSTED && awaitsVenueOrderPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_ORDER_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && awaitsVenueOrderPosting() && refusesCurrent(reference,
      venueOrderPostingReference(number))) {
      return getCurrentState() == Stage.VENUE_ORDER_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failVenueOrderPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  public ExchangeChangeResult failVenueOrderPosting(Clock clock) {
    return changeStage(Stage.VENUE_ORDER_POSTING_FAILED, clock.instant());
  }

  public boolean awaitsVenueOrderPosting() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_ORDER_POSTING_TRIGGERED || stage == Stage.VENUE_ORDER_POSTING_FAILED;
  }

  public boolean hasConverted() {
    var last = lastVenueOrder();
    return last != null && last.state() == VenueOrderState.COMPLETED && !last.reprices()
      && isFinishedWithVenueOrder(last);
  }

  public CryptoAmount payoutAmount(Margin margin) {
    if (!hasConverted()) {
      throw new IllegalStateException("Exchange %s has not converted its deposit in %s".formatted(publicId,
        getCurrentState()));
    }
    return proceedsLessVenueFeesAndMargin(margin);
  }

  private CryptoAmount proceedsLessVenueFeesAndMargin(Margin margin) {
    var receive = pair.receive();
    var proceedsLessVenueFees = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.proceeds()).value()
        .subtract(Objects.requireNonNull(order.venueFee()).value()))
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    var payout = proceedsLessVenueFees.multiply(BigDecimal.ONE.subtract(margin.rate()))
      .setScale(Math.min(receive.decimals(), VENUE_WITHDRAWAL_DECIMALS), RoundingMode.DOWN);
    return new CryptoAmount(payout, receive);
  }

  public List<Function<Exchange, ExchangeChangeResult>> payoutSteps(CryptoAmount amount, Clock clock) {
    return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_TRIGGERED, clock.instant()),
      exchange -> exchange.recordPayout(amount));
  }

  public ExchangeChangeResult recordPayout(CryptoAmount amount) {
    if (getCurrentState() != Stage.PAYOUT_TRIGGERED || payout != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its payout to be recorded".formatted(publicId));
    }
    var reference = referenceOf(Stage.PAYOUT_TRIGGERED);
    var recorded = toBuilder().payout(PayoutTransfer.requested(reference, amount, recipientAddress)).build();
    return new ExchangeChangeResult(recorded, new PayoutRequested(publicId, reference, amount, recipientAddress));
  }

  public ExchangeChangeResult stopPayout(Clock clock) {
    return changeStage(Stage.PAYOUT_FAILED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> payoutResultSteps(PayoutResult result, Clock clock) {
    if (!awaitsPayout()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settlePayout(result, clock));
  }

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

  public ExchangeChangeResult failPayout(Clock clock) {
    return changeStage(Stage.PAYOUT_FAILED, clock.instant());
  }

  public boolean awaitsPayout() {
    var stage = getCurrentState();
    return payout != null && payout.state() == TransferState.REQUESTED
      && (stage == Stage.PAYOUT_TRIGGERED || stage == Stage.PAYOUT_FAILED);
  }

  public ExchangeChangeResult requestPayoutPosting(Clock clock) {
    return changeStage(Stage.PAYOUT_POSTING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> payoutPostingSteps(PostingOutcome outcome, Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsPayoutPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && getCurrentState() == Stage.PAYOUT_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failPayoutPosting(clock));
    }
    return List.of();
  }

  public ExchangeChangeResult failPayoutPosting(Clock clock) {
    return changeStage(Stage.PAYOUT_POSTING_FAILED, clock.instant());
  }

  public boolean awaitsPayoutPosting() {
    var stage = getCurrentState();
    return stage == Stage.PAYOUT_POSTING_TRIGGERED || stage == Stage.PAYOUT_POSTING_FAILED;
  }

  public CryptoAmount amountReceived() {
    return confirmedDeposit().amount();
  }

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

  public boolean canRefund(@Nullable CryptoAmount feeEstimate) {
    return refundableAmount().isGreaterThan(refundWithheld(feeEstimate));
  }

  public CryptoAmount refundableAmount() {
    return movedToHolding() ? Objects.requireNonNull(holdingMove).amount() : amountReceived();
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundSteps(RefundReason reason,
    @Nullable CryptoAmount feeEstimate, Clock clock) {
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    steps.add(exchange -> {
      var withReason = exchange.withRefundReason(reason);
      return withReason.changeStage(withReason.refundStage(), clock.instant());
    });
    steps.add(exchange -> exchange.recordRefund(feeEstimate));
    if (awaitsRefundOrder()) {
      steps.add(exchange -> exchange.carryOutRecovery(clock));
    }
    return List.copyOf(steps);
  }

  private ExchangeChangeResult carryingOutARefundOrder(ExchangeChangeResult change, Clock clock) {
    if (!awaitsRefundOrder()) {
      return change;
    }
    return new ExchangeChangeResult(change.exchange().carryOutRecovery(clock).exchange(), change.event());
  }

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
      new RefundRequested(publicId, reference, sent, destination, movedToHolding()));
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundScreeningSteps(RefundReason reason, Clock clock) {
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    steps.add(exchange -> exchange.withRefundReason(reason).changeStage(Stage.REFUND_SCREENING_TRIGGERED,
      clock.instant()));
    steps.add(Exchange::recordRefundScreening);
    if (awaitsRefundOrder()) {
      steps.add(exchange -> exchange.carryOutRecovery(clock));
    }
    return List.copyOf(steps);
  }

  private List<Function<Exchange, ExchangeChangeResult>> nextRefundScreeningSteps(Clock clock) {
    return List.of(exchange -> exchange.changeStage(Stage.REFUND_SCREENING_TRIGGERED, clock.instant()),
      Exchange::recordRefundScreening);
  }

  public ExchangeChangeResult recordRefundScreening() {
    if (getCurrentState() != Stage.REFUND_SCREENING_TRIGGERED) {
      throw new IllegalStateException("Exchange %s is not waiting for its refund screening to be recorded"
        .formatted(publicId));
    }
    var address = Objects.requireNonNull(refundAddress, "A refund screening needs a Refund Address");
    var number = refundScreening == null ? 1 : refundScreening.number() + 1;
    var reference = referenceOf(Stage.REFUND_SCREENING_TRIGGERED, number);
    var recorded = toBuilder().refundScreening(RefundScreening.requested(number, reference, address)).build();
    return new ExchangeChangeResult(recorded, new AddressScreeningRequested(publicId, reference, pair.send(),
      address));
  }

  public boolean screensAddressOnFile() {
    return getCurrentState() == Stage.REFUND_SCREENING_TRIGGERED && refundScreening != null
      && refundScreening.isAwaited() && refundScreening.address().equals(refundAddress);
  }

  public boolean awaitsRefundScreening(String reference) {
    var stage = getCurrentState();
    return refundScreening != null && refundScreening.isAwaited() && refundScreening.screens(reference, refundAddress)
      && (stage == Stage.REFUND_SCREENING_TRIGGERED || stage == Stage.REFUND_SCREENING_FAILED);
  }

  public boolean refundScreeningDecided(String reference) {
    return refundScreening != null && !refundScreening.isAwaited() && refundScreening.reference().equals(reference);
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundScreeningDecisionSteps(String reference,
    ScreeningDecision decision, @Nullable CryptoAmount feeEstimate, Clock clock) {
    if (!awaitsRefundScreening(reference)) {
      return List.of();
    }
    var decided = toBuilder().refundScreening(Objects.requireNonNull(refundScreening).decided(decision)).build();
    if (decision != ScreeningDecision.PROCEED) {
      var stops = getCurrentState() == Stage.REFUND_SCREENING_TRIGGERED;
      return List.of(exchange -> stops
        ? decided.changeStage(Stage.REFUND_SCREENING_FAILED, clock.instant())
        : new ExchangeChangeResult(decided, null));
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    steps.add(exchange -> decided.changeStage(Stage.REFUND_SCREENING_COMPLETED, clock.instant()));
    if (returnsFromTheVenue()) {
      steps.add(exchange -> exchange.changeStage(Stage.VENUE_RETURN_TRIGGERED, clock.instant()));
      steps.add(venueReturn == null ? Exchange::recordVenueReturn : Exchange::recordResentVenueReturn);
    } else if (refund != null) {
      steps.add(exchange -> exchange.changeStage(exchange.refundStage(), clock.instant()));
      steps.add(Exchange::recordResentRefund);
    } else if (canRefund(feeEstimate)) {
      steps.add(exchange -> exchange.changeStage(exchange.refundStage(), clock.instant()));
      steps.add(exchange -> exchange.recordRefund(feeEstimate));
    } else {
      steps.add(exchange -> exchange.changeStage(Stage.REFUND_UNAVAILABLE, clock.instant()));
    }
    return List.copyOf(steps);
  }

  public ExchangeChangeResult recordResentRefund() {
    var failed = Objects.requireNonNull(refund, "a refund to send again");
    if (getCurrentState() != refundStage() || failed.state() != TransferState.FAILED) {
      throw new IllegalStateException("Exchange %s is not waiting for its refund to be sent again"
        .formatted(publicId));
    }
    var destination = Objects.requireNonNull(refundAddress, "A refund needs a Refund Address");
    var again = RefundTransfer.requested(referenceOf(refundStage()) + ":" + (failed.attempt() + 1),
      failed.attempt() + 1, failed.amount(), failed.withheld(), destination);
    return new ExchangeChangeResult(toBuilder().refund(again).build(),
      new RefundRequested(publicId, again.reference(), again.amount(), again.destinationAddress(), movedToHolding()));
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundScreeningTimeoutSteps(String reference, Clock clock) {
    if (getCurrentState() != Stage.REFUND_SCREENING_TRIGGERED || !awaitsRefundScreening(reference)) {
      return List.of();
    }
    return List.of(exchange -> exchange.changeStage(Stage.REFUND_SCREENING_FAILED, clock.instant()));
  }

  public ExchangeChangeResult stopRefundUnavailable(RefundReason reason, Clock clock) {
    return carryingOutARefundOrder(withRefundReason(reason).changeStage(Stage.REFUND_UNAVAILABLE, clock.instant()),
      clock);
  }

  public ExchangeChangeResult stopWithoutRefundAddress(RefundReason reason, Clock clock) {
    return carryingOutARefundOrder(withRefundReason(reason).changeStage(Stage.REFUND_ADDRESS_MISSING,
      clock.instant()), clock);
  }

  public boolean awaitsRefundAddress() {
    return ownStageAwaitsRefundAddress()
      || (refundAddress == null && heldRefundAddress == null && anExtraDepositCanBeToldOfARefundAddress());
  }

  public boolean ownStageHoldsRefundAddress() {
    var stage = getCurrentState();
    return heldRefundAddress != null
      && (LATE_CLAIM_STAGES.contains(stage) || stage == Stage.VENUE_RETURN_ADDRESS_MISSING
        || stage == Stage.HOLDING_MOVE_FAILED);
  }

  public boolean ownStageAwaitsRefundAddress() {
    return refundAddress == null && switch (getCurrentState()) {
      case REFUND_ADDRESS_MISSING -> true;
      case HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED,
        HOLDING_POSTING_FAILED, VENUE_RETURN_ADDRESS_MISSING -> heldRefundAddress == null;
      default -> false;
    };
  }

  public boolean holdsALateRefundAddress() {
    return heldRefundAddress != null && (lateClaim() || getCurrentState() == Stage.HOLDING_MOVE_FAILED);
  }

  public boolean isRefundDecided() {
    return refundReason != null && !refundStillToRequest();
  }

  private boolean refundStillToRequest() {
    return switch (getCurrentState()) {
      case REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_COMPLETED, REFUND_SCREENING_FAILED -> true;
      case REFUND_FAILED -> refund == null;
      case HOLDING_MOVE_FAILED -> refundAddress != null
        && (holdingMove == null || holdingMove.state() != TransferState.REQUESTED);
      default -> refundStillToRequestForGivenAddress();
    };
  }

  private boolean refundStillToRequestForGivenAddress() {
    return refundAddress != null && switch (getCurrentState()) {
      case REFUND_ADDRESS_MISSING, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, VENUE_RETURN_ADDRESS_MISSING ->
        true;
      default -> false;
    };
  }

  public boolean refundAddressGivenWith(String address, IdempotencyKey key) {
    if (!key.equals(refundAddressKey)) {
      return false;
    }
    if (!address.equals(heldRefundAddress != null ? heldRefundAddress : refundAddress)) {
      throw IdempotencyException.keyReused(key);
    }
    return true;
  }

  public ExchangeChangeResult giveRefundAddress(String address, IdempotencyKey key) {
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(key, "key");
    if (!awaitsRefundAddress()) {
      throw RefundAddressNotWantedException.of(publicId);
    }
    if (getCurrentState() == Stage.VENUE_RETURN_ADDRESS_MISSING || lateClaim()) {
      return new ExchangeChangeResult(toBuilder().heldRefundAddress(address).refundAddressKey(key).build(), null);
    }
    return new ExchangeChangeResult(toBuilder().refundAddress(address).refundAddressKey(key).build(),
      ownStageAwaitsRefundAddress() ? new RefundAddressGiven(publicId) : null);
  }

  public boolean refundAddressSettable() {
    return getCurrentState() == Stage.REFUND_SCREENING_FAILED
      || (refundNotYetRequested()
        && somethingWillBeRefunded()
        && !refundUnderWayForAddressOnFile())
      || anExtraDepositCanBeToldOfARefundAddress()
      || (extraDeposits.stream().anyMatch(ExtraDeposit::refundScreeningStopped) && !refundUnderWayForAddressOnFile());
  }

  private boolean refundNotYetRequested() {
    var stage = getCurrentState();
    return refund == null && venueReturn == null
      && stage != Stage.REFUND_TRIGGERED && stage != Stage.UNAPPROVED_REFUND_TRIGGERED
      && stage != Stage.HOLDING_REFUND_TRIGGERED && stage.status() != Status.REFUNDED;
  }

  private boolean somethingWillBeRefunded() {
    var stage = getCurrentState();
    return stage.status() != Status.FINISHED && stage.status() != Status.EXPIRED
      && stage != Stage.REFUND_UNAVAILABLE;
  }

  private boolean refundUnderWayForAddressOnFile() {
    return refundAddress != null && getCurrentState().status() == Status.REFUND_PENDING;
  }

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

  public ExchangeChangeResult setRefundAddress(RefundAddressOrder order) {
    Objects.requireNonNull(order, "order");
    if (!refundAddressSettable()) {
      throw RefundAddressNotSettableException.of(publicId);
    }
    var orders = new ArrayList<>(refundAddressOrders);
    orders.add(order);
    var tellsTheWorkflow = ownStageAwaitsRefundAddress()
      || (heldRefundAddress != null && LATE_CLAIM_STAGES.contains(getCurrentState()))
      || getCurrentState() == Stage.VENUE_RETURN_ADDRESS_MISSING
      || getCurrentState() == Stage.HOLDING_MOVE_FAILED
      || getCurrentState() == Stage.REFUND_SCREENING_FAILED;
    var updated = toBuilder().refundAddress(order.refundAddress()).refundAddressKey(null).refundAddressOrders(orders)
      .heldRefundAddress(null).build();
    return new ExchangeChangeResult(updated, tellsTheWorkflow ? new RefundAddressGiven(publicId) : null);
  }

  public boolean heldRefundAddressDecidedWith(HeldRefundAddressOrder order) {
    var earlier = heldRefundAddressOrders.stream()
      .filter(decided -> decided.idempotencyKey().equals(order.idempotencyKey()))
      .findFirst();
    if (earlier.isEmpty()) {
      return false;
    }
    if (!earlier.get().equals(order)) {
      throw IdempotencyException.heldRefundAddressKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public void requireHeldRefundAddress(String address) {
    if (!holdsALateRefundAddress() || !address.equals(heldRefundAddress)) {
      throw HeldRefundAddressNotOpenException.of(publicId);
    }
  }

  public ExchangeChangeResult decideHeldRefundAddress(HeldRefundAddressOrder order) {
    Objects.requireNonNull(order, "order");
    requireHeldRefundAddress(order.refundAddress());
    var orders = new ArrayList<>(heldRefundAddressOrders);
    orders.add(order);
    var decided = toBuilder().heldRefundAddressOrders(orders).build();
    return switch (order.outcome()) {
      case RELEASE -> new ExchangeChangeResult(decided.releaseHeldRefundAddress().exchange(),
        LATE_CLAIM_STAGES.contains(getCurrentState()) || getCurrentState() == Stage.HOLDING_MOVE_FAILED
          ? new RefundAddressGiven(publicId)
          : null);
      case REFUSE -> new ExchangeChangeResult(
        decided.toBuilder().heldRefundAddress(null).refundAddressKey(null).build(), null);
    };
  }

  public ExchangeChangeResult failRefundRequest(RefundReason reason, Clock clock) {
    return carryingOutARefundOrder(withRefundReason(reason).changeStage(Stage.REFUND_FAILED, clock.instant()), clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundResultSteps(TransferResult result, Clock clock) {
    if (!awaitsRefund()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleRefund(result, clock));
  }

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

  public ExchangeChangeResult failRefund(Clock clock) {
    return changeStage(Stage.REFUND_FAILED, clock.instant());
  }

  public boolean awaitsRefund() {
    var stage = getCurrentState();
    return refund != null && refund.state() == TransferState.REQUESTED
      && (stage == refundStage() || stage == Stage.REFUND_FAILED);
  }

  public ExchangeChangeResult requestRefundPosting(Clock clock) {
    return changeStage(Stage.REFUND_POSTING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundPostingSteps(PostingOutcome outcome, Clock clock) {
    return refundPostingSteps(refundPostingReference(), outcome, clock);
  }

  public List<Function<Exchange, ExchangeChangeResult>> refundPostingSteps(String reference, PostingOutcome outcome,
    Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsRefundPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.REFUND_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && awaitsRefundPosting() && refusesCurrent(reference,
      refundPostingReference())) {
      return getCurrentState() == Stage.REFUND_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failRefundPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  public String refundPostingReference() {
    return attemptReference(referenceOf(Stage.REFUND_POSTING_TRIGGERED));
  }

  public ExchangeChangeResult failRefundPosting(Clock clock) {
    return changeStage(Stage.REFUND_POSTING_FAILED, clock.instant());
  }

  public boolean awaitsRefundPosting() {
    var stage = getCurrentState();
    return stage == Stage.REFUND_POSTING_TRIGGERED || stage == Stage.REFUND_POSTING_FAILED;
  }

  public @Nullable Instant holdingMoveDueAt(HoldingMoveDelay delay) {
    if (getCurrentState() != Stage.REFUND_ADDRESS_MISSING) {
      return null;
    }
    return stageHistory.getLast().changedAt().toInstant().plus(delay.duration());
  }

  public boolean canMoveToHolding(@Nullable CryptoAmount feeEstimate) {
    var feeWithheldByEachTransfer = refundWithheld(feeEstimate);
    var moved = CryptoAmount.difference(amountReceived(), feeWithheldByEachTransfer);
    return moved.isGreaterThan(feeWithheldByEachTransfer);
  }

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

  public ExchangeChangeResult failHoldingMoveRequest(Clock clock) {
    return changeStage(Stage.HOLDING_MOVE_FAILED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> holdingMoveResultSteps(TransferResult result, Clock clock) {
    if (!awaitsHoldingMove()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleHoldingMove(result, clock));
  }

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

  public ExchangeChangeResult failHoldingMove(Clock clock) {
    return changeStage(Stage.HOLDING_MOVE_FAILED, clock.instant());
  }

  public boolean awaitsHoldingMove() {
    var stage = getCurrentState();
    return holdingMove != null && holdingMove.state() == TransferState.REQUESTED
      && (stage == Stage.HOLDING_MOVE_TRIGGERED || stage == Stage.HOLDING_MOVE_FAILED);
  }

  public ExchangeChangeResult requestHoldingPosting(Clock clock) {
    return changeStage(Stage.HOLDING_POSTING_TRIGGERED, clock.instant());
  }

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

  public ExchangeChangeResult failHoldingPosting(Clock clock) {
    return changeStage(Stage.HOLDING_POSTING_FAILED, clock.instant());
  }

  public HoldingMove completedHoldingMove() {
    if (holdingMove == null || holdingMove.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed move to the holding wallet".formatted(publicId));
    }
    return holdingMove;
  }

  public Stage refundStage() {
    if (refundReason == null) {
      throw new IllegalStateException("Exchange %s has no refund due".formatted(publicId));
    }
    return movedToHolding() ? Stage.HOLDING_REFUND_TRIGGERED : refundReason.refundStage();
  }

  public String sweepReference() {
    return sweep != null ? sweep.reference() : referenceOf(Stage.SWEEP_TRIGGERED);
  }

  public String holdingMoveReference() {
    return holdingMove != null ? holdingMove.reference() : referenceOf(Stage.HOLDING_MOVE_TRIGGERED);
  }

  public String refundReference() {
    return refund != null ? refund.reference() : referenceOf(refundStage());
  }

  public boolean restartsOnRetry() {
    return switch (getCurrentState()) {
      case SWEEP_FAILED -> sweep == null;
      case HOLDING_MOVE_FAILED -> holdingMove == null;
      case REFUND_FAILED -> refund == null || screensRefundRetry();
      case VENUE_RETURN_FAILED -> screensVenueReturnRetry();
      default -> false;
    };
  }

  public boolean screensRefundRetry() {
    return refundScreening != null && refund != null && refund.state() == TransferState.FAILED;
  }

  public boolean screensVenueReturnRetry() {
    return refundScreening != null && venueReturn != null && venueReturn.state() == TransferState.FAILED;
  }

  public boolean returnsFromTheVenue() {
    return sweep != null && sweep.state() == TransferState.COMPLETED;
  }

  public boolean movedToHolding() {
    return holdingMove != null && holdingMove.state() == TransferState.COMPLETED;
  }

  public boolean hasDrifted(CryptoAmount freshReceive, ApprovalThreshold threshold) {
    if (freshReceive.asset() != pair.receive()) {
      throw new IllegalArgumentException("A fresh Estimate of %s is in %s, got %s".formatted(pair, pair.receive(),
        freshReceive));
    }
    var originalReceiveForAmountReceived = receiveAmount.value().multiply(amountReceived().value())
      .divide(sendAmount.value(), MathContext.DECIMAL128);
    var lowestWithinThreshold = originalReceiveForAmountReceived
      .multiply(BigDecimal.ONE.subtract(threshold.fraction()));
    return freshReceive.value().compareTo(lowestWithinThreshold) < 0;
  }

  public ExchangeChangeResult awaitApproval(CryptoAmount freshReceive, ApprovalTimeout timeout, Clock clock) {
    var now = clock.instant();
    return toBuilder().approval(Approval.awaiting(freshReceive, now.plus(timeout.duration()))).build()
      .changeStage(Stage.AWAITING_APPROVAL, now);
  }

  public boolean awaitsApproval(Clock clock) {
    return getCurrentState() == Stage.AWAITING_APPROVAL && approval != null && approval.answer() == null
      && clock.instant().isBefore(approval.deadline());
  }

  public boolean approvalAnsweredWith(ApprovalAnswer answer, IdempotencyKey key) {
    if (approval == null || !key.equals(approval.answerKey())) {
      return false;
    }
    if (answer != approval.answer()) {
      throw IdempotencyException.keyReused(key);
    }
    return true;
  }

  public ExchangeChangeResult answerApproval(ApprovalAnswer answer, IdempotencyKey key, Clock clock) {
    Objects.requireNonNull(answer, "answer");
    Objects.requireNonNull(key, "key");
    if (!awaitsApproval(clock)) {
      throw ApprovalNotWantedException.of(publicId);
    }
    var answered = Objects.requireNonNull(approval).answered(answer, key, clock.instant());
    return new ExchangeChangeResult(toBuilder().approval(answered).build(), new ApprovalAnswered(publicId));
  }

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

  public CryptoAmount grossProceeds() {
    var gross = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.proceeds()).value())
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(gross, pair.receive());
  }

  public CryptoAmount venueFees() {
    var fees = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.venueFee()).value())
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(fees, pair.receive());
  }

  private List<VenueOrder> completedVenueOrders() {
    return venueOrders.stream()
      .filter(order -> !isSellBack(order) && order.state() == VenueOrderState.COMPLETED)
      .toList();
  }

  public boolean recoveryOrderedWith(RecoveryOrder order) {
    var earlier = recoveries.stream()
      .filter(ordered -> ordered.idempotencyKey().equals(order.idempotencyKey()))
      .findFirst();
    if (earlier.isEmpty()) {
      return false;
    }
    if (!earlier.get().isOrderOf(order)) {
      throw IdempotencyException.recoveryKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public @Nullable OperatorRecovery openRecovery() {
    if (recoveries.isEmpty()) {
      return null;
    }
    var last = recoveries.getLast();
    var enteredAt = stageHistory.getLast().changedAt().toInstant();
    return !last.isCarriedOut() && last.stage() == getCurrentState() && !last.orderedAt().isBefore(enteredAt)
      ? last
      : null;
  }

  public Optional<Stage> retryStop() {
    return RETRY_STAGES.contains(getCurrentState()) ? Optional.of(getCurrentState()) : Optional.empty();
  }

  public boolean retryOffered() {
    return openRecovery() == null && !restartRunning() && RETRY_STAGES.contains(getCurrentState());
  }

  public boolean restartRunning() {
    if (recoveries.isEmpty() || !RESTARTING_STOPS.contains(getCurrentState())) {
      return false;
    }
    var last = recoveries.getLast();
    var enteredAt = stageHistory.getLast().changedAt().toInstant();
    return last.isCarriedOut() && last.action() == RecoveryAction.RETRY && last.stage() == getCurrentState()
      && !last.orderedAt().isBefore(enteredAt);
  }

  public ExchangeChangeResult restartFailed(Clock clock) {
    if (!RESTARTING_STOPS.contains(getCurrentState())) {
      throw new IllegalStateException("Exchange %s restarts no step in %s".formatted(publicId, getCurrentState()));
    }
    return changeStage(getCurrentState(), clock.instant());
  }

  public boolean returnOffered() {
    if (openRecovery() != null) {
      return false;
    }
    return switch (getCurrentState()) {
      case VENUE_ORDER_FAILED -> hasBeen(Stage.SWEEP_POSTING_COMPLETED) && !venueOrders.isEmpty()
        && (venueOrders.stream().allMatch(order -> order.state() == VenueOrderState.FAILED)
          || (partConverted() && sellBackAmount().isPositive()));
      case PAYOUT_FAILED -> payoutCannotLand() && sellBackAmount().isPositive();
      case VENUE_RETURN_ADDRESS_MISSING -> heldRefundAddress != null;
      default -> false;
    };
  }

  public boolean refundOffered() {
    return openRecovery() == null && !restartRunning() && getCurrentState() == Stage.SWEEP_FAILED
      && (sweep == null || sweep.state() == TransferState.FAILED);
  }

  public ExchangeChangeResult orderRecovery(RecoveryOrder order, Clock clock) {
    Objects.requireNonNull(order, "order");
    var offered = switch (order.action()) {
      case RETRY -> retryOffered();
      case RETURN -> returnOffered();
      case REFUND -> refundOffered();
    };
    if (!offered) {
      throw RecoveryNotOfferedException.of(publicId, order.action(), getCurrentState());
    }
    var ordered = new ArrayList<>(recoveries);
    ordered.add(OperatorRecovery.ordered(order, getCurrentState(), clock.instant()));
    return new ExchangeChangeResult(toBuilder().recoveries(ordered).build(), new RecoveryOrdered(publicId));
  }

  public boolean awaitsRetry() {
    var open = openRecovery();
    return open != null && open.action() == RecoveryAction.RETRY;
  }

  public boolean awaitsReturnOrder() {
    var open = openRecovery();
    return open != null && open.action() == RecoveryAction.RETURN;
  }

  public boolean awaitsRefundOrder() {
    var open = openRecovery();
    return open != null && open.action() == RecoveryAction.REFUND;
  }

  public List<Function<Exchange, ExchangeChangeResult>> retrySteps(Margin margin, Clock clock) {
    if (!awaitsRetry()) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    switch (getCurrentState()) {
      case DEPOSIT_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(Stage.DEPOSIT_POSTING_TRIGGERED,
        clock.instant()));
      case DEPOSIT_SCREENING_FAILED -> steps.add(exchange -> exchange.changeStage(
        Stage.DEPOSIT_SCREENING_TRIGGERED, clock.instant()));
      case SWEEP_FAILED -> steps.addAll(sweepRetrySteps(clock));
      case HOLDING_MOVE_FAILED -> steps.addAll(holdingMoveRetrySteps(clock));
      case REFUND_FAILED -> steps.addAll(refundRetrySteps(clock));
      case REFUND_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(Stage.REFUND_POSTING_TRIGGERED,
        clock.instant()));
      case VENUE_CREDIT_FAILED -> steps.add(exchange -> exchange.changeStage(Stage.VENUE_CREDIT_TRIGGERED,
        clock.instant()));
      case SWEEP_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(Stage.SWEEP_POSTING_TRIGGERED,
        clock.instant()));
      case VENUE_ORDER_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(
        Stage.VENUE_ORDER_POSTING_TRIGGERED, clock.instant()));
      case VENUE_ORDER_FAILED -> steps.add(exchange -> exchange.retryVenueOrder(clock));
      case PAYOUT_FAILED -> steps.addAll(payoutRetrySteps(margin, clock));
      case VENUE_RETURN_FAILED -> steps.addAll(venueReturnRetrySteps(clock));
      case REFUND_SCREENING_FAILED -> steps.addAll(nextRefundScreeningSteps(clock));
      case VENUE_SELL_BACK_FAILED -> steps.add(exchange -> exchange.retrySellBack(clock));
      case VENUE_SELL_BACK_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(
        Stage.VENUE_SELL_BACK_POSTING_TRIGGERED, clock.instant()));
      case VENUE_RETURN_SHORTFALL_FAILED -> steps.add(exchange -> exchange.changeStage(
        Stage.VENUE_RETURN_SHORTFALL_TRIGGERED, clock.instant()));
      case VENUE_RETURN_SURPLUS_POSTING_FAILED -> steps.add(exchange -> exchange.changeStage(
        Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, clock.instant()));
      default -> throw new ExchangeStateMachineException(this, "retry a step");
    }
    steps.add(exchange -> exchange.carryOutRecovery(clock));
    return List.copyOf(steps);
  }

  private ExchangeChangeResult retryVenueOrder(Clock clock) {
    var last = Objects.requireNonNull(lastVenueOrder(), "a Venue Order to retry");
    var next = last.number() + 1;
    var order = switch (last.state()) {
      case REQUESTED -> last;
      case FAILED -> VenueOrder.requested(next, referenceOf(Stage.VENUE_ORDER_TRIGGERED, next), last.amount(),
        pair.receive());
      case COMPLETED -> VenueOrder.requested(next, referenceOf(Stage.VENUE_ORDER_TRIGGERED, next),
        Objects.requireNonNull(last.tradableRemainder(), "a remainder to sell"), pair.receive());
    };
    return withVenueOrder(order).changeStage(Stage.VENUE_ORDER_TRIGGERED, clock.instant());
  }

  private List<Function<Exchange, ExchangeChangeResult>> payoutRetrySteps(Margin margin, Clock clock) {
    if (payout == null) {
      var amount = proceedsLessVenueFeesAndMargin(margin);
      return amount.isPositive() ? payoutSteps(amount, clock) : List.of();
    }
    if (payout.state() == TransferState.REQUESTED) {
      var requested = payout;
      return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_TRIGGERED, clock.instant()),
        exchange -> new ExchangeChangeResult(exchange, new PayoutRequested(publicId, requested.reference(),
          requested.amount(), requested.recipientAddress())));
    }
    var attempt = payout.attempt() + 1;
    var reference = referenceOf(Stage.PAYOUT_TRIGGERED) + ":" + attempt;
    var amount = proceedsLessVenueFeesAndMargin(margin);
    var again = PayoutTransfer.requested(reference, attempt, amount, recipientAddress);
    return List.of(exchange -> exchange.changeStage(Stage.PAYOUT_TRIGGERED, clock.instant()),
      exchange -> new ExchangeChangeResult(exchange.toBuilder().payout(again).build(),
        new PayoutRequested(publicId, reference, amount, recipientAddress)));
  }

  private List<Function<Exchange, ExchangeChangeResult>> sweepRetrySteps(Clock clock) {
    if (sweep == null) {
      return List.of();
    }
    var again = sweep.state() == TransferState.REQUESTED
      ? sweep
      : SweepTransfer.requested(referenceOf(Stage.SWEEP_TRIGGERED) + ":" + (sweep.attempt() + 1),
        sweep.attempt() + 1, sweep.amount(), sweep.destinationAddress());
    return List.of(exchange -> exchange.changeStage(Stage.SWEEP_TRIGGERED, clock.instant()),
      exchange -> new ExchangeChangeResult(exchange.toBuilder().sweep(again).build(),
        new SweepRequested(publicId, again.reference(), again.amount(), again.destinationAddress())));
  }

  private List<Function<Exchange, ExchangeChangeResult>> holdingMoveRetrySteps(Clock clock) {
    if (holdingMove == null) {
      return List.of(exchange -> exchange.changeStage(Stage.REFUND_ADDRESS_MISSING, clock.instant()));
    }
    var again = holdingMove.state() == TransferState.REQUESTED
      ? holdingMove
      : HoldingMove.requested(referenceOf(Stage.HOLDING_MOVE_TRIGGERED) + ":" + (holdingMove.attempt() + 1),
        holdingMove.attempt() + 1, holdingMove.amount(), holdingMove.withheld());
    return List.of(exchange -> exchange.changeStage(Stage.HOLDING_MOVE_TRIGGERED, clock.instant()),
      exchange -> new ExchangeChangeResult(exchange.toBuilder().holdingMove(again).build(),
        new HoldingMoveRequested(publicId, again.reference(), again.amount())));
  }

  private List<Function<Exchange, ExchangeChangeResult>> refundRetrySteps(Clock clock) {
    if (refund == null) {
      return List.of();
    }
    if (screensRefundRetry()) {
      return nextRefundScreeningSteps(clock);
    }
    var stage = refundStage();
    var again = refund.state() == TransferState.REQUESTED
      ? refund
      : RefundTransfer.requested(referenceOf(stage) + ":" + (refund.attempt() + 1), refund.attempt() + 1,
        refund.amount(), refund.withheld(), refund.destinationAddress());
    return List.of(exchange -> exchange.changeStage(stage, clock.instant()),
      exchange -> new ExchangeChangeResult(exchange.toBuilder().refund(again).build(),
        new RefundRequested(publicId, again.reference(), again.amount(), again.destinationAddress(),
          movedToHolding())));
  }

  private List<Function<Exchange, ExchangeChangeResult>> venueReturnRetrySteps(Clock clock) {
    var returned = Objects.requireNonNull(venueReturn, "a return to retry");
    if (screensVenueReturnRetry()) {
      return nextRefundScreeningSteps(clock);
    }
    var again = returned.state() == TransferState.REQUESTED
      ? returned
      : VenueReturnTransfer.requested(referenceOf(Stage.VENUE_RETURN_TRIGGERED) + ":" + (returned.attempt() + 1),
        returned.attempt() + 1, returned.amount(), returned.refundAddress());
    return List.of(exchange -> exchange.changeStage(Stage.VENUE_RETURN_TRIGGERED, clock.instant()),
      exchange -> new ExchangeChangeResult(exchange.toBuilder().venueReturn(again).build(),
        new VenueReturnRequested(publicId, again.reference(), again.amount(), again.refundAddress())));
  }

  public ExchangeChangeResult carryOutRecovery(Clock clock) {
    if (recoveries.isEmpty() || recoveries.getLast().isCarriedOut()) {
      throw new IllegalStateException("Exchange %s has no recovery order to carry out".formatted(publicId));
    }
    var orders = new ArrayList<>(recoveries);
    orders.set(orders.size() - 1, recoveries.getLast().carriedOut(clock.instant()));
    return new ExchangeChangeResult(toBuilder().recoveries(orders).build(), null);
  }

  public boolean awaitsVenueReturnRequest() {
    return switch (getCurrentState()) {
      case VENUE_ORDER_FAILED -> awaitsReturnOrder() && !partConverted();
      case VENUE_RETURN_ADDRESS_MISSING -> !returnsConvertedDeposit()
        && (refundAddress != null || awaitsReturnOrder());
      case VENUE_SELL_BACK_POSTING_COMPLETED -> refundAddress != null && hasSoldBack() && !shortfall().isPositive()
        && !surplus().isPositive();
      case VENUE_RETURN_SHORTFALL_COMPLETED, VENUE_RETURN_SURPLUS_POSTING_COMPLETED -> refundAddress != null;
      default -> false;
    };
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueReturnSteps(Clock clock) {
    return venueReturnSteps(clock, false);
  }

  private List<Function<Exchange, ExchangeChangeResult>> venueReturnSteps(Clock clock, boolean screens) {
    if (!awaitsVenueReturnRequest()) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    var releases = refundAddress == null && heldRefundAddress != null;
    if (releases) {
      steps.add(Exchange::releaseHeldRefundAddress);
    }
    var addressOnFile = refundAddress != null || releases;
    if (addressOnFile) {
      var first = screens ? Stage.REFUND_SCREENING_TRIGGERED : Stage.VENUE_RETURN_TRIGGERED;
      steps.add(exchange -> exchange.withRefundReason(RefundReason.EXCHANGE_FAILED)
        .changeStage(first, clock.instant()));
      steps.add(screens ? Exchange::recordRefundScreening : Exchange::recordVenueReturn);
    } else {
      steps.add(exchange -> exchange.withRefundReason(RefundReason.EXCHANGE_FAILED)
        .changeStage(Stage.VENUE_RETURN_ADDRESS_MISSING, clock.instant()));
    }
    if (awaitsReturnOrder()) {
      steps.add(exchange -> exchange.carryOutRecovery(clock));
    }
    return List.copyOf(steps);
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueReturnScreeningSteps(Clock clock) {
    if (getCurrentState() == Stage.REFUND_SCREENING_FAILED) {
      return returnsFromTheVenue() && refundAddress != null ? nextRefundScreeningSteps(clock) : List.of();
    }
    return venueReturnSteps(clock, true);
  }

  public ExchangeChangeResult releaseHeldRefundAddress() {
    var held = Objects.requireNonNull(heldRefundAddress, "a held Refund Address");
    return new ExchangeChangeResult(toBuilder().refundAddress(held).heldRefundAddress(null).build(), null);
  }

  public ExchangeChangeResult recordVenueReturn() {
    if (getCurrentState() != Stage.VENUE_RETURN_TRIGGERED || venueReturn != null) {
      throw new IllegalStateException("Exchange %s is not waiting for its return to be recorded".formatted(publicId));
    }
    var destination = Objects.requireNonNull(refundAddress, "A return needs a Refund Address");
    var amount = venueReturnAmount();
    var reference = referenceOf(Stage.VENUE_RETURN_TRIGGERED);
    var recorded = toBuilder().venueReturn(VenueReturnTransfer.requested(reference, 1, amount, destination)).build();
    return new ExchangeChangeResult(recorded, new VenueReturnRequested(publicId, reference, amount, destination));
  }

  public ExchangeChangeResult recordResentVenueReturn() {
    var failed = Objects.requireNonNull(venueReturn, "a return to send again");
    if (getCurrentState() != Stage.VENUE_RETURN_TRIGGERED || failed.state() != TransferState.FAILED) {
      throw new IllegalStateException("Exchange %s is not waiting for its return to be sent again"
        .formatted(publicId));
    }
    var destination = Objects.requireNonNull(refundAddress, "A return needs a Refund Address");
    var again = VenueReturnTransfer.requested(referenceOf(Stage.VENUE_RETURN_TRIGGERED) + ":" + (failed.attempt() + 1),
      failed.attempt() + 1, failed.amount(), destination);
    return new ExchangeChangeResult(toBuilder().venueReturn(again).build(),
      new VenueReturnRequested(publicId, again.reference(), again.amount(), again.refundAddress()));
  }

  public CryptoAmount venueReturnAmount() {
    var swept = completedSweep().amount();
    var decimals = Math.min(swept.asset().decimals(), VENUE_WITHDRAWAL_DECIMALS);
    return swept.value().scale() > decimals
      ? new CryptoAmount(swept.value().setScale(decimals, RoundingMode.DOWN), swept.asset())
      : swept;
  }

  public boolean awaitsVenueReturn() {
    var stage = getCurrentState();
    return venueReturn != null && venueReturn.state() == TransferState.REQUESTED
      && (stage == Stage.VENUE_RETURN_TRIGGERED || stage == Stage.VENUE_RETURN_FAILED);
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueReturnResultSteps(PayoutResult result, Clock clock) {
    if (!awaitsVenueReturn()) {
      return List.of();
    }
    return List.of(exchange -> exchange.settleVenueReturn(result, clock));
  }

  public ExchangeChangeResult settleVenueReturn(PayoutResult result, Clock clock) {
    var returned = Objects.requireNonNull(venueReturn, "a return to settle");
    var settled = toBuilder().venueReturn(returned.settled(result)).build();
    if (result.outcome() == PayoutOutcome.COMPLETED) {
      return settled.changeStage(Stage.VENUE_RETURN_COMPLETED, clock.instant());
    }
    if (getCurrentState() == Stage.VENUE_RETURN_TRIGGERED) {
      return settled.changeStage(Stage.VENUE_RETURN_FAILED, clock.instant());
    }
    return new ExchangeChangeResult(settled, null);
  }

  public ExchangeChangeResult failVenueReturn(Clock clock) {
    return changeStage(Stage.VENUE_RETURN_FAILED, clock.instant());
  }

  public ExchangeChangeResult requestVenueReturnPosting(Clock clock) {
    return changeStage(Stage.VENUE_RETURN_POSTING_TRIGGERED, clock.instant());
  }

  public List<Function<Exchange, ExchangeChangeResult>> venueReturnPostingSteps(PostingOutcome outcome,
    Clock clock) {
    var stage = getCurrentState();
    if (outcome == PostingOutcome.POSTED
      && (stage == Stage.VENUE_RETURN_POSTING_TRIGGERED || stage == Stage.VENUE_RETURN_POSTING_FAILED)) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_RETURN_POSTING_COMPLETED, clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && stage == Stage.VENUE_RETURN_POSTING_TRIGGERED) {
      return List.of(exchange -> exchange.failVenueReturnPosting(clock));
    }
    return List.of();
  }

  public ExchangeChangeResult failVenueReturnPosting(Clock clock) {
    return changeStage(Stage.VENUE_RETURN_POSTING_FAILED, clock.instant());
  }

  public VenueReturnTransfer completedVenueReturn() {
    if (venueReturn == null || venueReturn.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed return".formatted(publicId));
    }
    return venueReturn;
  }

  public boolean isSellBack(VenueOrder order) {
    return order.amount().asset() == pair.receive();
  }

  public @Nullable VenueOrder lastSellBack() {
    var last = lastVenueOrder();
    return last != null && isSellBack(last) ? last : null;
  }

  public boolean returnsConvertedDeposit() {
    return refundReason != null && (hasBeen(Stage.PAYOUT_FAILED) || partConverted());
  }

  private boolean partConverted() {
    return venueOrders.stream().noneMatch(order -> !isSellBack(order) && order.state() == VenueOrderState.REQUESTED)
      && completedVenueOrders().stream().anyMatch(order -> Objects.requireNonNull(order.sold()).isPositive());
  }

  private CryptoAmount unsoldSendAmount() {
    var sweptValue = completedSweep().amount().value();
    var converted = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.sold()).value().add(order.leftover().value()))
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(sweptValue.subtract(converted).max(BigDecimal.ZERO), pair.send());
  }

  public CryptoAmount sellBackAmount() {
    var proceedsLessVenueFees = completedVenueOrders().stream()
      .map(order -> Objects.requireNonNull(order.proceeds()).value()
        .subtract(Objects.requireNonNull(order.venueFee()).value()))
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(proceedsLessVenueFees.max(BigDecimal.ZERO), pair.receive());
  }

  private boolean payoutCannotLand() {
    return payout == null || payout.state() == TransferState.FAILED;
  }

  public boolean awaitsSellBackRequest() {
    return switch (getCurrentState()) {
      case PAYOUT_FAILED -> awaitsReturnOrder();
      case VENUE_ORDER_FAILED -> awaitsReturnOrder() && partConverted();
      case VENUE_RETURN_ADDRESS_MISSING -> returnsConvertedDeposit()
        && (refundAddress != null || awaitsReturnOrder());
      default -> false;
    };
  }

  public List<Function<Exchange, ExchangeChangeResult>> sellBackSteps(Clock clock) {
    if (!awaitsSellBackRequest()) {
      return List.of();
    }
    var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
    var releases = refundAddress == null && heldRefundAddress != null;
    if (releases) {
      steps.add(Exchange::releaseHeldRefundAddress);
    }
    if (refundAddress != null || releases) {
      steps.add(exchange -> exchange.withRefundReason(RefundReason.EXCHANGE_FAILED)
        .changeStage(Stage.VENUE_SELL_BACK_TRIGGERED, clock.instant()));
      steps.add(Exchange::recordSellBack);
    } else {
      steps.add(exchange -> exchange.withRefundReason(RefundReason.EXCHANGE_FAILED)
        .changeStage(Stage.VENUE_RETURN_ADDRESS_MISSING, clock.instant()));
    }
    if (awaitsReturnOrder()) {
      steps.add(exchange -> exchange.carryOutRecovery(clock));
    }
    return List.copyOf(steps);
  }

  public ExchangeChangeResult recordSellBack() {
    var last = lastVenueOrder();
    if (getCurrentState() != Stage.VENUE_SELL_BACK_TRIGGERED || last == null || isSellBack(last)) {
      throw new IllegalStateException("Exchange %s is not waiting for its sell-back to be recorded"
        .formatted(publicId));
    }
    var number = last.number() + 1;
    var order = VenueOrder.requested(number, referenceOf(Stage.VENUE_ORDER_TRIGGERED, number), sellBackAmount(),
      pair.send());
    return new ExchangeChangeResult(withVenueOrder(order), new VenueOrderRequested(publicId, order.reference(),
      order.amount(), order.receiveAsset()));
  }

  public boolean awaitsSellBack() {
    var last = lastSellBack();
    var stage = getCurrentState();
    return last != null && last.state() == VenueOrderState.REQUESTED
      && (stage == Stage.VENUE_SELL_BACK_TRIGGERED || stage == Stage.VENUE_SELL_BACK_FAILED);
  }

  public List<Function<Exchange, ExchangeChangeResult>> sellBackResultSteps(VenueOrderResult result, Clock clock) {
    if (!awaitsSellBack()) {
      return List.of();
    }
    var settled = Objects.requireNonNull(lastSellBack()).settled(result);
    if (result.outcome() == VenueOrderOutcome.COMPLETED) {
      var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
      steps.add(exchange -> exchange.withVenueOrder(settled).changeStage(Stage.VENUE_SELL_BACK_COMPLETED,
        clock.instant()));
      if (!settled.posts()) {
        steps.add(exchange -> exchange.changeStage(Stage.VENUE_SELL_BACK_FAILED, clock.instant()));
      }
      return List.copyOf(steps);
    }
    return getCurrentState() == Stage.VENUE_SELL_BACK_TRIGGERED
      ? List.of(exchange -> exchange.withVenueOrder(settled).changeStage(Stage.VENUE_SELL_BACK_FAILED,
        clock.instant()))
      : List.of(exchange -> new ExchangeChangeResult(exchange.withVenueOrder(settled), null));
  }

  public ExchangeChangeResult failSellBack(Clock clock) {
    return changeStage(Stage.VENUE_SELL_BACK_FAILED, clock.instant());
  }

  public ExchangeChangeResult requestSellBackPosting(Clock clock) {
    var last = lastSellBack();
    if (getCurrentState() != Stage.VENUE_SELL_BACK_COMPLETED || last == null
      || last.state() != VenueOrderState.COMPLETED || !last.posts()) {
      throw new IllegalStateException("Exchange %s has no sell-back to record".formatted(publicId));
    }
    return changeStage(Stage.VENUE_SELL_BACK_POSTING_TRIGGERED, clock.instant());
  }

  public String sellBackPostingReference() {
    return venueOrderPostingReference(Objects.requireNonNull(lastSellBack(), "a sell-back").number());
  }

  public boolean awaitsSellBackPosting() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_SELL_BACK_POSTING_TRIGGERED || stage == Stage.VENUE_SELL_BACK_POSTING_FAILED;
  }

  public List<Function<Exchange, ExchangeChangeResult>> sellBackPostingSteps(String reference,
    PostingOutcome outcome, Clock clock) {
    var last = lastSellBack();
    if (last == null || !awaitsSellBackPosting()) {
      return List.of();
    }
    if (outcome == PostingOutcome.POSTED) {
      var steps = new ArrayList<Function<Exchange, ExchangeChangeResult>>();
      steps.add(exchange -> exchange.changeStage(Stage.VENUE_SELL_BACK_POSTING_COMPLETED, clock.instant()));
      if (last.reprices()) {
        steps.add(exchange -> exchange.changeStage(Stage.VENUE_SELL_BACK_FAILED, clock.instant()));
      }
      return List.copyOf(steps);
    }
    if (refusesCurrent(reference, sellBackPostingReference())) {
      return getCurrentState() == Stage.VENUE_SELL_BACK_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failSellBackPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  public ExchangeChangeResult failSellBackPosting(Clock clock) {
    return changeStage(Stage.VENUE_SELL_BACK_POSTING_FAILED, clock.instant());
  }

  public CryptoAmount withheldVenueFeesOf(VenueOrder sellBack) {
    var firstPosted = venueOrders.stream()
      .filter(order -> isSellBack(order) && order.state() == VenueOrderState.COMPLETED && order.posts())
      .findFirst();
    return firstPosted.isPresent() && firstPosted.get().number() == sellBack.number()
      ? venueFees()
      : new CryptoAmount(BigDecimal.ZERO, pair.receive());
  }

  public CryptoAmount sellBackYield() {
    var yielded = venueOrders.stream()
      .filter(order -> isSellBack(order) && order.state() == VenueOrderState.COMPLETED)
      .map(order -> Objects.requireNonNull(order.proceeds()).value())
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CryptoAmount(yielded.add(unsoldSendAmount().value()), pair.send());
  }

  public CryptoAmount shortfall() {
    return CryptoAmount.difference(completedSweep().amount(), sellBackYield());
  }

  public CryptoAmount surplus() {
    return CryptoAmount.difference(sellBackYield(), completedSweep().amount());
  }

  public boolean hasSoldBack() {
    var last = lastSellBack();
    return getCurrentState() == Stage.VENUE_SELL_BACK_POSTING_COMPLETED && last != null && !last.reprices();
  }

  public List<Function<Exchange, ExchangeChangeResult>> sellBackSettlementSteps(Clock clock) {
    if (!hasSoldBack()) {
      return List.of();
    }
    if (shortfall().isPositive()) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_RETURN_SHORTFALL_TRIGGERED, clock.instant()));
    }
    if (surplus().isPositive()) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED,
        clock.instant()));
    }
    return List.of();
  }

  public String shortfallOrigin() {
    var entered = stageHistory.stream().filter(entry -> entry.stage() == Stage.VENUE_RETURN_SHORTFALL_TRIGGERED)
      .count();
    var first = publicId + ":VENUE_RETURN_SHORTFALL";
    return entered <= 1 ? first : first + ":" + entered;
  }

  public boolean awaitsShortfall(String origin) {
    return getCurrentState() == Stage.VENUE_RETURN_SHORTFALL_TRIGGERED && origin.equals(shortfallOrigin());
  }

  public List<Function<Exchange, ExchangeChangeResult>> shortfallResultSteps(String origin, boolean posted,
    Clock clock) {
    if (!awaitsShortfall(origin)) {
      return List.of();
    }
    var next = posted ? Stage.VENUE_RETURN_SHORTFALL_COMPLETED : Stage.VENUE_RETURN_SHORTFALL_FAILED;
    return List.of(exchange -> exchange.changeStage(next, clock.instant()));
  }

  public String surplusPostingReference() {
    return attemptReference(referenceOf(Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED));
  }

  public boolean awaitsSurplusPosting() {
    var stage = getCurrentState();
    return stage == Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED
      || stage == Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED;
  }

  public List<Function<Exchange, ExchangeChangeResult>> surplusPostingSteps(String reference, PostingOutcome outcome,
    Clock clock) {
    if (outcome == PostingOutcome.POSTED && awaitsSurplusPosting()) {
      return List.of(exchange -> exchange.changeStage(Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
        clock.instant()));
    }
    if (outcome == PostingOutcome.REFUSED && awaitsSurplusPosting()
      && refusesCurrent(reference, surplusPostingReference())) {
      return getCurrentState() == Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED
        ? List.of(exchange -> exchange.refusePosting(reference).exchange().failSurplusPosting(clock))
        : List.of(exchange -> exchange.refusePosting(reference));
    }
    return List.of();
  }

  public ExchangeChangeResult failSurplusPosting(Clock clock) {
    return changeStage(Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED, clock.instant());
  }

  private ExchangeChangeResult retrySellBack(Clock clock) {
    var last = Objects.requireNonNull(lastSellBack(), "a sell-back to retry");
    var next = last.number() + 1;
    var order = switch (last.state()) {
      case REQUESTED -> last;
      case FAILED -> VenueOrder.requested(next, referenceOf(Stage.VENUE_ORDER_TRIGGERED, next), last.amount(),
        pair.send());
      case COMPLETED -> VenueOrder.requested(next, referenceOf(Stage.VENUE_ORDER_TRIGGERED, next),
        Objects.requireNonNull(last.tradableRemainder(), "a remainder to sell back"), pair.send());
    };
    return withVenueOrder(order).changeStage(Stage.VENUE_SELL_BACK_TRIGGERED, clock.instant());
  }

  public List<ExchangeTransfer> transfers() {
    var transfers = new ArrayList<ExchangeTransfer>();
    if (sweep != null) {
      transfers.add(ExchangeTransfer.of(sweep));
    }
    if (payout != null) {
      transfers.add(ExchangeTransfer.of(payout));
    }
    if (venueReturn != null) {
      transfers.add(ExchangeTransfer.of(venueReturn));
    }
    if (holdingMove != null) {
      transfers.add(ExchangeTransfer.of(holdingMove));
    }
    if (refund != null) {
      transfers.add(ExchangeTransfer.of(refund, movedToHolding()));
    }
    return List.copyOf(transfers);
  }

  public @Nullable VenueOrder lastVenueOrder() {
    return venueOrders.isEmpty() ? null : venueOrders.getLast();
  }

  private Exchange withVenueOrder(VenueOrder order) {
    var orders = new ArrayList<>(venueOrders.stream().filter(each -> each.number() != order.number()).toList());
    orders.add(order);
    return toBuilder().venueOrders(List.copyOf(orders)).build();
  }

  public boolean hasBeen(Stage stage) {
    return stageHistory.stream().anyMatch(entry -> entry.stage() == stage);
  }

  public String referenceOf(Stage stage) {
    return publicId + ":" + stage.name();
  }

  public String referenceOf(Stage stage, int number) {
    return referenceOf(stage) + ":" + number;
  }

  public boolean isDelayed() {
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_FAILED, DEPOSIT_SCREENING_FAILED, SWEEP_FAILED, VENUE_CREDIT_FAILED,
        SWEEP_POSTING_FAILED, VENUE_ORDER_FAILED, VENUE_ORDER_POSTING_FAILED, PAYOUT_FAILED, REFUND_FAILED,
        HOLDING_MOVE_FAILED, VENUE_RETURN_FAILED, REFUND_SCREENING_FAILED, VENUE_SELL_BACK_FAILED,
        VENUE_SELL_BACK_POSTING_FAILED, VENUE_RETURN_SHORTFALL_FAILED, VENUE_RETURN_SURPLUS_POSTING_FAILED -> true;
      default -> false;
    };
  }

  public @Nullable VerifyingReason verifyingReason() {
    if (ownStatus() == Status.VERIFYING) {
      return VerifyingReason.DEPOSIT_SCREENING;
    }
    if (openExtraDeposits() > 0) {
      return VerifyingReason.IRREGULAR_DEPOSIT;
    }
    return overlaidExtraDeposits() > 0 ? VerifyingReason.DEPOSIT_REVIEW : null;
  }

  public static UUID newExchangeId() {
    return UuidCreator.getRandomBased();
  }

  public Status status() {
    if (overlaidExtraDeposits() > 0) {
      return Status.VERIFYING;
    }
    return refundPendingExtraDeposits() > 0 ? Status.REFUND_PENDING : ownStatus();
  }

  public Status ownStatus() {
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

  public ExchangeChangeResult startCooldown(AddressCooldown cooldown, LateDepositWindow window, Clock clock) {
    var now = clock.instant();
    if (depositAddressCooldown != null || !isFinishedWithAddress(window, now)) {
      throw new ExchangeStateMachineException(this, "start the Deposit Address cooldown");
    }
    var started = DepositAddressCooldown.endingAt(now.plus(cooldown.duration()));
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(started).build(), null);
  }

  public ExchangeChangeResult releaseAddress(Clock clock) {
    var now = clock.instant();
    if (depositAddressCooldown == null || now.isBefore(depositAddressCooldown.endsAt())
      || depositAddressCooldown.isReleased() || depositAddressCooldown.isHeld()) {
      throw new ExchangeStateMachineException(this, "release its Deposit Address");
    }
    var open = firstExtraDepositKeepingTheAddress();
    if (open.isPresent()) {
      return holdAddress(open.get().transferId(), clock);
    }
    return new ExchangeChangeResult(toBuilder().depositAddressCooldown(depositAddressCooldown.released(now)).build(),
      new DepositAddressReleaseRequested(publicId));
  }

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
        HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, REFUND_UNAVAILABLE, VENUE_RETURN_POSTING_COMPLETED,
        VENUE_RETURN_POSTING_FAILED -> true;
      case EXPIRED -> !now.isBefore(lateDepositDeadline(window));
      default -> false;
    };
  }

  private ExchangeChangeResult changeStage(Stage next, Instant at) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(stageHistory);
    history.add(StageHistory.newStage(next, at));
    var changed = toBuilder().stageHistory(List.copyOf(history)).build();
    return new ExchangeChangeResult(changed, action.apply(changed));
  }

  private static StateChangedEvent statusChanged(Exchange changed) {
    return new ExchangeStatusChanged(changed.publicId(), changed.status(),
      changed.stageHistory().getLast().changedAt().toInstant());
  }

  private static StateChangedEvent postingRequested(Exchange changed) {
    var deposit = changed.confirmedDeposit();
    return new DepositPostingRequested(changed.publicId(), changed.depositPostingReference(),
      deposit.amount());
  }

  private static StateChangedEvent screeningRequested(Exchange changed) {
    var deposit = changed.confirmedDeposit();
    return new DepositScreeningRequested(changed.publicId(), changed.referenceOf(Stage.DEPOSIT_SCREENING_TRIGGERED),
      changed.depositAddress(), deposit.transactionHash(), deposit.amount());
  }

  private static StateChangedEvent venueCreditRequested(Exchange changed) {
    var sweep = changed.completedSweep();
    return new VenueCreditRequested(changed.publicId(), changed.referenceOf(Stage.VENUE_CREDIT_TRIGGERED),
      sweep.amount().asset(), Objects.requireNonNull(sweep.transactionHash()));
  }

  private static StateChangedEvent sweepPostingRequested(Exchange changed) {
    var sweep = changed.completedSweep();
    return new SweepPostingRequested(changed.publicId(), changed.sweepPostingReference(),
      sweep.amount(), sweep.networkFee());
  }

  private static StateChangedEvent venueOrderRequested(Exchange changed) {
    var order = Objects.requireNonNull(changed.lastVenueOrder(), "a Venue Order to request");
    return new VenueOrderRequested(changed.publicId(), order.reference(), order.amount(), order.receiveAsset());
  }

  private static StateChangedEvent venueOrderPostingRequested(Exchange changed) {
    var order = Objects.requireNonNull(changed.lastVenueOrder(), "a Venue Order to record");
    return new VenueOrderPostingRequested(changed.publicId(), changed.venueOrderPostingReference(order.number()),
      order.number(),
      Objects.requireNonNull(order.sold()), Objects.requireNonNull(order.proceeds()),
      Objects.requireNonNull(order.venueFee()), order.leftover());
  }

  private static StateChangedEvent sellBackPostingRequested(Exchange changed) {
    var order = Objects.requireNonNull(changed.lastSellBack(), "a sell-back to record");
    return new SellBackPostingRequested(changed.publicId(), changed.sellBackPostingReference(), order.number(),
      Objects.requireNonNull(order.sold()), Objects.requireNonNull(order.proceeds()),
      Objects.requireNonNull(order.venueFee()), order.leftover(), changed.withheldVenueFeesOf(order));
  }

  private static StateChangedEvent shortfallWriteOffDue(Exchange changed) {
    return new WriteOffDue(changed.publicId(), new RecordWriteOff(changed.shortfallOrigin(), changed.publicId(),
      null, changed.shortfall(), LedgerAccount.OWED_TO_GUESTS, SHORTFALL_REASON));
  }

  private static StateChangedEvent surplusPostingRequested(Exchange changed) {
    return new VenueReturnSurplusPostingRequested(changed.publicId(), changed.surplusPostingReference(),
      changed.surplus());
  }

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

  private static StateChangedEvent venueReturnPostingRequested(Exchange changed) {
    var returned = changed.completedVenueReturn();
    return new VenueReturnPostingRequested(changed.publicId(),
      changed.referenceOf(Stage.VENUE_RETURN_POSTING_TRIGGERED),
      Objects.requireNonNull(returned.amountReceived()), Objects.requireNonNull(returned.networkFee()),
      CryptoAmount.difference(changed.completedSweep().amount(), returned.amount()));
  }

  private static StateChangedEvent refundPostingRequested(Exchange changed) {
    var refund = changed.completedRefund();
    return new RefundPostingRequested(changed.publicId(), changed.refundPostingReference(),
      changed.refundableAmount(), refund.amount(), refund.withheld(), refund.networkFee(),
      changed.movedToHolding());
  }

  private static StateChangedEvent holdingPostingRequested(Exchange changed) {
    var move = changed.completedHoldingMove();
    return new HoldingPostingRequested(changed.publicId(), changed.referenceOf(Stage.HOLDING_POSTING_TRIGGERED),
      move.amount(), move.withheld(), move.networkFee());
  }

  public RefundTransfer completedRefund() {
    if (refund == null || refund.state() != TransferState.COMPLETED) {
      throw new IllegalStateException("Exchange %s has no completed refund".formatted(publicId));
    }
    return refund;
  }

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
