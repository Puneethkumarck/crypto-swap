package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.CooldownReviewNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.ReportNotDueException;
import com.cryptoswap.exchange.domain.exceptions.RescreenNotOfferedException;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true, access = PACKAGE)
public record ExtraDeposit(
  UUID publicId,
  UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  CryptoAmount amount,
  int confirmations,
  int requiredConfirmations,
  boolean belowMinimum,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  boolean delayed,
  @Nullable ExtraDepositReturn depositReturn,
  List<ExtraDepositOrder> orders,
  List<ExtraDepositHistory> statusHistory,
  Kind kind,
  List<CooldownReviewAction> reviewActions,
  @Nullable String heldOn,
  @Nullable Instant awaitingAddressSince,
  @Nullable ExtraDepositHoldingTransfer holdingMove,
  @Nullable ExtraDepositHoldingTransfer holdingRefund,
  @Nullable RefundScreening refundScreening) implements StateProvider<ExtraDeposit.Status> {

  public static final int REFERENCE_HASH_LENGTH = 10;
  public static final int WORKFLOW_HASH_LENGTH = 12;
  public static final String REFERENCE_MARK = "X";
  public static final String WORKFLOW_ID_PREFIX = "extra-deposit-";
  public static final String DEPOSIT_RECEIVED = "Extra deposit received";
  public static final String DEPOSIT_RETURNED = "Extra deposit returned";
  public static final String DEPOSIT_DROPPED = "Extra deposit dropped";
  public static final String RETURN_FAILED_FEE = "Extra deposit return failed";
  public static final String DROPPED_AFTER_RETURN = "Extra deposit dropped after its return was sent";
  private static final String DROPPED_ORIGIN = "DROPPED";
  private static final String REFUSED = "ledger-service refused the Posting";
  private static final String DROPPED_REASON = "The custody vendor reports the transfer dropped";
  private static final String NO_REFUND_ADDRESS = "The Exchange has no Refund Address on file";
  private static final String NO_FEE_ESTIMATE = "custody-service gave no usable network-fee estimate";
  private static final String FEE_NOT_BELOW = "The network-fee estimate is at least the deposit";
  private static final String NO_MOVE_FEE = "custody-service gave no usable network-fee estimate for the move";
  private static final String TOO_SMALL_TO_MOVE = "The deposit is no larger than the move's and the refund's fees";
  private static final String TOO_SMALL_TO_CLAIM = "The amount moved is no larger than the refund's fee";
  private static final String NO_CLAIM_FEE = "custody-service gave no usable network-fee estimate for the refund";
  public static final String DEPOSIT_MOVED = "Extra deposit moved to the holding wallet";
  public static final String DEPOSIT_CLAIMED = "Extra deposit refunded from the holding wallet";
  private static final String SCREENING_HOLDS = "compliance-service holds the deposit for review";
  private static final String SCREENING_REFUSES = "compliance-service refused the deposit; it is held for review";
  private static final String LATE_CONFIRMATION = "The transfer confirmed after an operator closed the record";
  private static final String REFUND_SCREENING_HOLDS = "compliance-service holds the Refund Address; nothing is sent";
  private static final String REFUND_SCREENING_REFUSES = "compliance-service refused the Refund Address; nothing is sent";

  public enum Kind {
    IRREGULAR, COOLDOWN
  }

  public enum Status {
    CONFIRMING, CONFIRMED, DROPPED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, RETURN_TRIGGERED, RETURN_COMPLETED, RETURN_FAILED, RETURN_POSTING_TRIGGERED, RETURN_POSTING_COMPLETED, RETURN_POSTING_FAILED, RETURN_FEE_POSTING_TRIGGERED, RETURN_FEE_POSTING_COMPLETED, RETURN_FEE_POSTING_FAILED, DROP_POSTING_TRIGGERED, DROP_POSTING_COMPLETED, DROP_POSTING_FAILED, CLOSED, SCREENING_TRIGGERED, SCREENING_COMPLETED, SCREENING_HELD, REFUND_ADDRESS_MISSING, REFUND_UNAVAILABLE, KEPT, REFUND_DECIDED, HOLDING_MOVE_TRIGGERED, HOLDING_MOVE_COMPLETED, HOLDING_MOVE_FAILED, HOLDING_POSTING_TRIGGERED, HOLDING_POSTING_COMPLETED, HOLDING_POSTING_FAILED, HOLDING_REFUND_TRIGGERED, HOLDING_REFUND_COMPLETED, HOLDING_REFUND_FAILED, HOLDING_REFUND_POSTING_TRIGGERED, HOLDING_REFUND_POSTING_COMPLETED, HOLDING_REFUND_POSTING_FAILED, NOTHING_TO_REFUND, REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_COMPLETED, REFUND_SCREENING_FAILED
  }

  public enum Step {

    DEPOSIT(Status.DEPOSIT_POSTING_TRIGGERED, ExtraDepositWaitKind.POSTING), RETURN(Status.RETURN_TRIGGERED,
      ExtraDepositWaitKind.TRANSFER), RETURNED(Status.RETURN_POSTING_TRIGGERED, ExtraDepositWaitKind.POSTING), DROPPED(
        Status.DROP_POSTING_TRIGGERED,
        ExtraDepositWaitKind.POSTING), FEE(Status.RETURN_FEE_POSTING_TRIGGERED,
          ExtraDepositWaitKind.POSTING), SCREENING(
            Status.SCREENING_TRIGGERED, ExtraDepositWaitKind.SCREENING), HOLD(Status.HOLDING_MOVE_TRIGGERED,
              ExtraDepositWaitKind.TRANSFER), HELD(Status.HOLDING_POSTING_TRIGGERED,
                ExtraDepositWaitKind.POSTING), CLAIM(Status.HOLDING_REFUND_TRIGGERED,
                  ExtraDepositWaitKind.TRANSFER), CLAIMED(
                    Status.HOLDING_REFUND_POSTING_TRIGGERED, ExtraDepositWaitKind.POSTING), ADDRESS(
                      Status.REFUND_SCREENING_TRIGGERED, ExtraDepositWaitKind.SCREENING);

    private final Status triggered;
    private final ExtraDepositWaitKind kind;

    Step(Status triggered, ExtraDepositWaitKind kind) {
      this.triggered = triggered;
      this.kind = kind;
    }

    public ExtraDepositWaitKind kind() {
      return kind;
    }

    static Optional<Step> awaitedIn(Status status) {
      for (var step : values()) {
        if (step.triggered == status) {
          return Optional.of(step);
        }
      }
      return Optional.empty();
    }
  }

  static final Set<Status> SETTLED = EnumSet.of(Status.DROPPED, Status.DROP_POSTING_COMPLETED,
    Status.RETURN_POSTING_COMPLETED, Status.CLOSED, Status.HOLDING_REFUND_POSTING_COMPLETED,
    Status.NOTHING_TO_REFUND);
  static final Set<Status> AWAITING_ADDRESS = EnumSet.of(Status.REFUND_ADDRESS_MISSING,
    Status.HOLDING_MOVE_TRIGGERED, Status.HOLDING_MOVE_COMPLETED, Status.HOLDING_MOVE_FAILED,
    Status.HOLDING_POSTING_TRIGGERED, Status.HOLDING_POSTING_COMPLETED, Status.HOLDING_POSTING_FAILED);
  static final Set<Status> UNLISTED = EnumSet.of(Status.CONFIRMING, Status.CONFIRMED, Status.DROPPED,
    Status.CLOSED, Status.DROP_POSTING_TRIGGERED, Status.DROP_POSTING_COMPLETED, Status.DROP_POSTING_FAILED);
  static final Set<Status> POSTED_WITH_NO_RETURN_IN_FLIGHT = EnumSet.of(Status.DEPOSIT_POSTING_COMPLETED,
    Status.RETURN_FAILED, Status.RETURN_FEE_POSTING_COMPLETED,
    Status.REFUND_ADDRESS_MISSING, Status.REFUND_UNAVAILABLE);
  static final Set<Status> SCREENING = EnumSet.of(Status.SCREENING_TRIGGERED, Status.SCREENING_COMPLETED,
    Status.SCREENING_HELD);
  static final Set<Status> REVIEWED = EnumSet.of(Status.KEPT, Status.REFUND_DECIDED);
  static final Set<Status> AWAITING_REVIEW = EnumSet.of(Status.SCREENING_HELD, Status.KEPT);
  static final Set<Status> REFUND_DUE = EnumSet.of(Status.SCREENING_COMPLETED, Status.REFUND_DECIDED);
  static final Set<Status> REFUSED_POSTINGS = EnumSet.of(Status.DEPOSIT_POSTING_FAILED, Status.RETURN_POSTING_FAILED,
    Status.RETURN_FEE_POSTING_FAILED, Status.DROP_POSTING_FAILED, Status.HOLDING_POSTING_FAILED,
    Status.HOLDING_REFUND_POSTING_FAILED);
  static final Set<Status> REFUND_SCREENING = EnumSet.of(Status.REFUND_SCREENING_TRIGGERED,
    Status.REFUND_SCREENING_COMPLETED, Status.REFUND_SCREENING_FAILED);
  static final Set<Status> FAILED_HOLDING_TRANSFERS = EnumSet.of(Status.HOLDING_MOVE_FAILED,
    Status.HOLDING_REFUND_FAILED);

  // @formatter:off
  static final StateMachine<Status, ExtraDeposit> STATE_MACHINE = StateMachine.<Status, ExtraDeposit>builder()
    .withExceptionProvider(ExtraDepositStateMachineException::new)
    .withTransitionsFrom(Status.CONFIRMING, Set.of(Status.CONFIRMED, Status.DROPPED, Status.CLOSED),
      StateMachine.noAction())
    .withTransition(Status.CONFIRMED, Status.DEPOSIT_POSTING_TRIGGERED, ExtraDeposit::depositPostingRequest)
    .withTransition(Status.CONFIRMED, Status.DROPPED, StateMachine.noAction())
    .withTransitionsFrom(Status.DEPOSIT_POSTING_TRIGGERED,
      Set.of(Status.DEPOSIT_POSTING_COMPLETED, Status.DEPOSIT_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.DEPOSIT_POSTING_FAILED, Status.DEPOSIT_POSTING_TRIGGERED,
      ExtraDeposit::depositPostingRequest)
    .withTransition(Status.DEPOSIT_POSTING_FAILED, Status.DROPPED, StateMachine.noAction())
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.DROP_POSTING_TRIGGERED,
      ExtraDeposit::dropPostingRequest)
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.CLOSED, StateMachine.noAction())
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.SCREENING_TRIGGERED, ExtraDeposit::screeningRequest)
    .withTransition(Status.SCREENING_TRIGGERED, Status.SCREENING_TRIGGERED, ExtraDeposit::screeningRequest)
    .withTransitionsFrom(Status.SCREENING_TRIGGERED, Set.of(Status.SCREENING_COMPLETED, Status.SCREENING_HELD),
      StateMachine.noAction())
    .withTransition(Status.SCREENING_TRIGGERED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.SCREENING_COMPLETED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransitionsFrom(Status.SCREENING_COMPLETED,
      Set.of(Status.REFUND_ADDRESS_MISSING, Status.REFUND_UNAVAILABLE), StateMachine.noAction())
    .withTransition(Status.SCREENING_COMPLETED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.SCREENING_HELD, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.SCREENING_HELD, Status.SCREENING_TRIGGERED, ExtraDeposit::screeningRequest)
    .withTransitionsFrom(Status.SCREENING_HELD, Set.of(Status.KEPT, Status.REFUND_DECIDED), StateMachine.noAction())
    .withTransition(Status.KEPT, Status.REFUND_DECIDED, StateMachine.noAction())
    .withTransition(Status.KEPT, Status.SCREENING_TRIGGERED, ExtraDeposit::screeningRequest)
    .withTransition(Status.KEPT, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_DECIDED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransitionsFrom(Status.REFUND_DECIDED,
      Set.of(Status.REFUND_ADDRESS_MISSING, Status.REFUND_UNAVAILABLE), StateMachine.noAction())
    .withTransition(Status.REFUND_DECIDED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.CLOSED, StateMachine.noAction())
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.REFUND_UNAVAILABLE, StateMachine.noAction())
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.HOLDING_MOVE_TRIGGERED, ExtraDeposit::holdingMoveRequest)
    .withTransitionsFrom(Status.REFUND_ADDRESS_MISSING,
      Set.of(Status.HOLDING_MOVE_FAILED, Status.NOTHING_TO_REFUND), StateMachine.noAction())
    .withTransitionsFrom(Status.HOLDING_MOVE_TRIGGERED,
      Set.of(Status.HOLDING_MOVE_COMPLETED, Status.HOLDING_MOVE_FAILED), StateMachine.noAction())
    .withTransitionsFrom(Status.HOLDING_MOVE_FAILED, Set.of(Status.REFUND_ADDRESS_MISSING, Status.CLOSED),
      StateMachine.noAction())
    .withTransition(Status.CLOSED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.CLOSED, Status.DEPOSIT_POSTING_TRIGGERED, ExtraDeposit::depositPostingRequest)
    .withTransition(Status.CLOSED, Status.DROPPED, StateMachine.noAction())
    .withTransition(Status.HOLDING_MOVE_FAILED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.HOLDING_MOVE_COMPLETED, Status.HOLDING_POSTING_TRIGGERED,
      ExtraDeposit::holdingPostingRequest)
    .withTransitionsFrom(Status.HOLDING_POSTING_TRIGGERED,
      Set.of(Status.HOLDING_POSTING_COMPLETED, Status.HOLDING_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.HOLDING_POSTING_FAILED, Status.HOLDING_POSTING_TRIGGERED,
      ExtraDeposit::holdingPostingRequest)
    .withTransition(Status.HOLDING_POSTING_COMPLETED, Status.HOLDING_REFUND_TRIGGERED,
      ExtraDeposit::holdingRefundRequest)
    .withTransitionsFrom(Status.HOLDING_POSTING_COMPLETED,
      Set.of(Status.NOTHING_TO_REFUND, Status.HOLDING_REFUND_FAILED), StateMachine.noAction())
    .withTransitionsFrom(Status.HOLDING_REFUND_TRIGGERED,
      Set.of(Status.HOLDING_REFUND_COMPLETED, Status.HOLDING_REFUND_FAILED), StateMachine.noAction())
    .withTransition(Status.HOLDING_REFUND_FAILED, Status.HOLDING_POSTING_COMPLETED, StateMachine.noAction())
    .withTransition(Status.HOLDING_REFUND_COMPLETED, Status.HOLDING_REFUND_POSTING_TRIGGERED,
      ExtraDeposit::holdingRefundPostingRequest)
    .withTransitionsFrom(Status.HOLDING_REFUND_POSTING_TRIGGERED,
      Set.of(Status.HOLDING_REFUND_POSTING_COMPLETED, Status.HOLDING_REFUND_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.HOLDING_REFUND_POSTING_FAILED, Status.HOLDING_REFUND_POSTING_TRIGGERED,
      ExtraDeposit::holdingRefundPostingRequest)
    .withTransition(Status.REFUND_UNAVAILABLE, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.REFUND_UNAVAILABLE, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_UNAVAILABLE, Status.CLOSED, StateMachine.noAction())
    .withTransitionsFrom(Status.RETURN_TRIGGERED, Set.of(Status.RETURN_COMPLETED, Status.RETURN_FAILED),
      StateMachine.noAction())
    .withTransition(Status.RETURN_COMPLETED, Status.RETURN_POSTING_TRIGGERED, ExtraDeposit::returnPostingRequest)
    .withTransitionsFrom(Status.RETURN_POSTING_TRIGGERED,
      Set.of(Status.RETURN_POSTING_COMPLETED, Status.RETURN_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.RETURN_POSTING_FAILED, Status.RETURN_POSTING_TRIGGERED,
      ExtraDeposit::returnPostingRequest)
    .withTransition(Status.RETURN_FAILED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.RETURN_FAILED, Status.RETURN_FEE_POSTING_TRIGGERED, ExtraDeposit::feePostingRequest)
    .withTransition(Status.RETURN_FAILED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.RETURN_FAILED, Status.CLOSED, StateMachine.noAction())
    .withTransitionsFrom(Status.RETURN_FEE_POSTING_TRIGGERED,
      Set.of(Status.RETURN_FEE_POSTING_COMPLETED, Status.RETURN_FEE_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.RETURN_FEE_POSTING_COMPLETED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.RETURN_FEE_POSTING_COMPLETED, Status.DROP_POSTING_TRIGGERED,
      ExtraDeposit::dropPostingRequest)
    .withTransition(Status.RETURN_FEE_POSTING_COMPLETED, Status.CLOSED, StateMachine.noAction())
    .withTransition(Status.RETURN_FEE_POSTING_FAILED, Status.RETURN_FEE_POSTING_TRIGGERED,
      ExtraDeposit::feePostingRequest)
    .withTransitionsFrom(Status.DROP_POSTING_TRIGGERED,
      Set.of(Status.DROP_POSTING_COMPLETED, Status.DROP_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.DROP_POSTING_FAILED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.SCREENING_COMPLETED, Status.REFUND_SCREENING_TRIGGERED,
      ExtraDeposit::refundScreeningRequest)
    .withTransition(Status.REFUND_DECIDED, Status.REFUND_SCREENING_TRIGGERED, ExtraDeposit::refundScreeningRequest)
    .withTransition(Status.REFUND_ADDRESS_MISSING, Status.REFUND_SCREENING_TRIGGERED,
      ExtraDeposit::refundScreeningRequest)
    .withTransition(Status.HOLDING_POSTING_COMPLETED, Status.REFUND_SCREENING_TRIGGERED,
      ExtraDeposit::refundScreeningRequest)
    .withTransition(Status.REFUND_SCREENING_TRIGGERED, Status.REFUND_SCREENING_TRIGGERED,
      ExtraDeposit::refundScreeningRequest)
    .withTransition(Status.REFUND_SCREENING_FAILED, Status.REFUND_SCREENING_TRIGGERED,
      ExtraDeposit::refundScreeningRequest)
    .withTransitionsFrom(Status.REFUND_SCREENING_TRIGGERED,
      Set.of(Status.REFUND_SCREENING_COMPLETED, Status.REFUND_SCREENING_FAILED), StateMachine.noAction())
    .withTransition(Status.REFUND_SCREENING_TRIGGERED, Status.DROP_POSTING_TRIGGERED,
      ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_SCREENING_FAILED, Status.DROP_POSTING_TRIGGERED, ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_SCREENING_COMPLETED, Status.DROP_POSTING_TRIGGERED,
      ExtraDeposit::dropPostingRequest)
    .withTransition(Status.REFUND_SCREENING_COMPLETED, Status.RETURN_TRIGGERED, ExtraDeposit::returnRequest)
    .withTransition(Status.REFUND_SCREENING_COMPLETED, Status.HOLDING_REFUND_TRIGGERED,
      ExtraDeposit::holdingRefundRequest)
    .withTransitionsFrom(Status.REFUND_SCREENING_COMPLETED, Set.of(Status.REFUND_UNAVAILABLE,
      Status.HOLDING_REFUND_FAILED, Status.NOTHING_TO_REFUND), StateMachine.noAction())
    .build();
  // @formatter:on

  public ExtraDeposit {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(firstSeenAt, "firstSeenAt");
    Objects.requireNonNull(kind, "kind");
    orders = List.copyOf(Objects.requireNonNull(orders, "orders"));
    reviewActions = List.copyOf(Objects.requireNonNull(reviewActions, "reviewActions"));
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("An extra deposit has at least one status");
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("An extra deposit has a positive amount, got " + amount);
    }
    if (confirmations < 0 || requiredConfirmations < 1) {
      throw new IllegalArgumentException("An extra deposit has %d of %d confirmations"
        .formatted(confirmations, requiredConfirmations));
    }
  }

  public static ExtraDeposit firstSeen(UUID exchangeId, String depositAddress, SeenDeposit seen, Kind kind,
    RequiredConfirmations required, ExtraDepositMinimums minimums, Clock clock) {
    return ExtraDeposit.builder()
      .kind(kind)
      .publicId(UuidCreator.getNameBasedSha1(exchangeId + ":" + seen.transferId()))
      .exchangeId(exchangeId)
      .depositAddress(depositAddress)
      .transferId(seen.transferId())
      .transactionHash(seen.transactionHash())
      .amount(seen.amount())
      .confirmations(seen.confirmations())
      .requiredConfirmations(required.of(seen.amount().asset()))
      .belowMinimum(minimums.isBelow(seen.amount()))
      .firstSeenAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .droppedAt(null)
      .delayed(false)
      .depositReturn(null)
      .orders(List.of())
      .reviewActions(List.of())
      .statusHistory(List.of(ExtraDepositHistory.newStatus(Status.CONFIRMING, UserDetails.SYSTEM_USER, null, clock)))
      .refundScreening(null)
      .build();
  }

  public static String referenceHashOf(String transferId) {
    return Sha256.hex(transferId).substring(0, REFERENCE_HASH_LENGTH);
  }

  public static String workflowIdOf(UUID exchangeId, String transferId) {
    return WORKFLOW_ID_PREFIX + exchangeId + "-" + Sha256.hex(transferId).substring(0, WORKFLOW_HASH_LENGTH);
  }

  public static Optional<String> referenceHashIn(String reference) {
    var parts = reference.split(":", -1);
    if (parts.length < 3 || !parts[1].startsWith(REFERENCE_MARK)
      || parts[1].length() != REFERENCE_MARK.length() + REFERENCE_HASH_LENGTH) {
      return Optional.empty();
    }
    return Optional.of(parts[1].substring(REFERENCE_MARK.length()));
  }

  public static boolean isExtraDepositReference(String reference) {
    return referenceHashIn(reference).isPresent();
  }

  public String referenceHash() {
    return referenceHashOf(transferId);
  }

  public String workflowId() {
    return workflowIdOf(exchangeId, transferId);
  }

  public String referenceOf(Step step) {
    return referenceOf(step, Math.max(1, timesEntered(step.triggered)));
  }

  public String referenceOf(Step step, int number) {
    return exchangeId + ":" + REFERENCE_MARK + referenceHash() + ":" + step.name() + ":" + number;
  }

  private int timesEntered(Status status) {
    return (int) statusHistory.stream().filter(entry -> entry.status() == status).count();
  }

  public int returnAttempt() {
    return timesEntered(Status.RETURN_TRIGGERED);
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  public boolean isSettled() {
    return SETTLED.contains(getCurrentState()) || wasClosed();
  }

  public boolean wasClosed() {
    return timesEntered(Status.CLOSED) > 0;
  }

  public boolean closedWhileConfirming() {
    var before = Status.CONFIRMING;
    for (var entry : statusHistory) {
      if (entry.status() == Status.CLOSED) {
        return before == Status.CONFIRMING;
      }
      before = entry.status();
    }
    return false;
  }

  public boolean keepsTheAddress() {
    return !belowMinimum && !isSettled() && !movedToHolding();
  }

  public boolean movedToHolding() {
    return timesEntered(Status.HOLDING_POSTING_COMPLETED) + timesEntered(Status.HOLDING_POSTING_FAILED) > 0;
  }

  public boolean moveRequested() {
    return timesEntered(Status.HOLDING_MOVE_TRIGGERED) + timesEntered(Status.HOLDING_MOVE_FAILED) > 0;
  }

  public boolean refundPending() {
    return kind == Kind.COOLDOWN && !belowMinimum && timesEntered(Status.REFUND_ADDRESS_MISSING) > 0
      && !isSettled();
  }

  public boolean awaitsRefundAddress(boolean addressOnFile) {
    return kind == Kind.COOLDOWN && !belowMinimum && !addressOnFile && !isReportedDropped()
      && AWAITING_ADDRESS.contains(getCurrentState());
  }

  public boolean canBeToldOfRefundAddress(boolean addressOnFile) {
    return awaitsRefundAddress(addressOnFile) && getCurrentState() != Status.HOLDING_MOVE_FAILED;
  }

  public Optional<Instant> holdingMoveDueAt(Duration delay) {
    if (kind != Kind.COOLDOWN || getCurrentState() != Status.REFUND_ADDRESS_MISSING || isReportedDropped()
      || awaitingAddressSince == null || pendingOrder().isPresent()) {
      return Optional.empty();
    }
    return Optional.of(awaitingAddressSince.plus(delay));
  }

  public Optional<LaterDepositState> laterDepositState(boolean addressOnFile, boolean addressHeld) {
    var status = getCurrentState();
    if (kind != Kind.COOLDOWN || belowMinimum || UNLISTED.contains(status) || wasClosed()) {
      return Optional.empty();
    }
    if (status == Status.RETURN_POSTING_COMPLETED || status == Status.HOLDING_REFUND_POSTING_COMPLETED) {
      return Optional.of(LaterDepositState.REFUNDED);
    }
    if (status == Status.NOTHING_TO_REFUND) {
      return Optional.of(LaterDepositState.NOTHING_TO_REFUND);
    }
    if (underReview() || SCREENING.contains(status) || status == Status.DEPOSIT_POSTING_TRIGGERED
      || status == Status.DEPOSIT_POSTING_COMPLETED || status == Status.DEPOSIT_POSTING_FAILED) {
      return Optional.of(LaterDepositState.CHECKING);
    }
    if (awaitsRefundAddress(addressOnFile) && status != Status.HOLDING_MOVE_FAILED && pendingOrder().isEmpty()) {
      return Optional.of(addressHeld ? LaterDepositState.ADDRESS_HELD : LaterDepositState.NO_REFUND_ADDRESS);
    }
    return Optional.of(LaterDepositState.REFUNDING);
  }

  public Optional<ExtraDepositHoldingTransfer> refundSent() {
    var status = getCurrentState();
    if (status == Status.HOLDING_REFUND_POSTING_COMPLETED) {
      return Optional.ofNullable(holdingRefund);
    }
    if (status == Status.RETURN_POSTING_COMPLETED && depositReturn != null) {
      return Optional.of(new ExtraDepositHoldingTransfer(depositReturn.attempt(), depositReturn.destinationAddress(),
        depositReturn.amount(), depositReturn.withheld(), depositReturn.state(), depositReturn.transactionHash(),
        depositReturn.networkFee()));
    }
    return Optional.empty();
  }

  public boolean needsMoveFee() {
    return kind == Kind.COOLDOWN && getCurrentState() == Status.REFUND_ADDRESS_MISSING && !isReportedDropped()
      && amount.asset().paysItsOwnNetworkFee();
  }

  public boolean countsAsOpen() {
    return kind == Kind.IRREGULAR && keepsTheAddress();
  }

  public boolean isScreened() {
    return kind == Kind.COOLDOWN && !belowMinimum;
  }

  public boolean restartsTheCooldown() {
    return kind == Kind.COOLDOWN && !belowMinimum && !closedWhileConfirming()
      && ((isSettled() && getCurrentState() != Status.DROPPED) || movedToHolding());
  }

  public boolean needsRefundFeeOn(String reference, ScreeningDecision decision, @Nullable String refundAddress) {
    return decision == ScreeningDecision.PROCEED && awaitsRefundScreening(reference, refundAddress)
      && !dropLeavesTheCoinsHere() && amount.asset().paysItsOwnNetworkFee();
  }

  private boolean awaitsRefundScreening(String reference, @Nullable String refundAddress) {
    return getCurrentState() == Status.REFUND_SCREENING_TRIGGERED && refundScreening != null
      && refundScreening.screens(reference, refundAddress);
  }

  private boolean dropLeavesTheCoinsHere() {
    return isReportedDropped() && !movedToHolding();
  }

  public boolean refundScreeningStopped() {
    return kind == Kind.COOLDOWN && (getCurrentState() == Status.REFUND_SCREENING_FAILED
      || (getCurrentState() == Status.REFUND_SCREENING_TRIGGERED && delayed));
  }

  public boolean refundStopped() {
    return refundScreeningStopped() || (kind == Kind.COOLDOWN && getCurrentState() == Status.REFUND_UNAVAILABLE);
  }

  public boolean screensRefundAddress() {
    return kind == Kind.COOLDOWN && (getCurrentState() == Status.REFUND_SCREENING_TRIGGERED
      || getCurrentState() == Status.REFUND_SCREENING_FAILED);
  }

  public boolean awaitsReview() {
    return kind == Kind.COOLDOWN && AWAITING_REVIEW.contains(getCurrentState());
  }

  public boolean underReview() {
    return kind == Kind.COOLDOWN && timesEntered(Status.SCREENING_HELD) > 0 && !isSettled();
  }

  public boolean reportDue() {
    return timesEntered(Status.KEPT) > 0 && reportMadeAt().isEmpty();
  }

  public Optional<Instant> reportMadeAt() {
    return reviewActions.stream().filter(action -> action.kind() == CooldownReviewAction.Kind.REPORT)
      .map(CooldownReviewAction::reportMadeAt).filter(Objects::nonNull).findFirst();
  }

  public Optional<String> heldScreeningReference() {
    if (timesEntered(Status.SCREENING_HELD) == 0) {
      return Optional.empty();
    }
    if (heldOn != null) {
      return Optional.of(heldOn);
    }
    var asked = timesEntered(Status.SCREENING_TRIGGERED);
    return asked == 0 ? Optional.empty() : Optional.of(referenceOf(Step.SCREENING, asked));
  }

  public boolean usesKey(String idempotencyKey) {
    return hasOrderKeyed(idempotencyKey)
      || reviewActions.stream().anyMatch(each -> each.idempotencyKey().equals(idempotencyKey));
  }

  public boolean isReplayOf(CooldownReviewAction action) {
    var earlier = reviewActions.stream().filter(each -> each.idempotencyKey().equals(action.idempotencyKey()))
      .findFirst();
    if (earlier.isEmpty()) {
      return false;
    }
    if (!earlier.get().sameAs(action)) {
      throw IdempotencyException.extraDepositKeyReused(action.idempotencyKey());
    }
    return true;
  }

  public boolean admitsDecision(CooldownReviewAction.Kind outcome) {
    return switch (outcome) {
      case REFUND -> awaitsReview();
      case KEEP -> kind == Kind.COOLDOWN && getCurrentState() == Status.SCREENING_HELD;
      case RESCREEN, REPORT -> false;
    };
  }

  public void requireReviewable(CooldownReviewAction.Kind kind) {
    var status = getCurrentState();
    switch (kind) {
      case REFUND, KEEP -> {
        if (!admitsDecision(kind)) {
          throw CooldownReviewNotOpenException.of(this);
        }
      }
      case RESCREEN -> {
        if (this.kind != Kind.COOLDOWN || status != Status.SCREENING_HELD) {
          throw RescreenNotOfferedException.of(this);
        }
      }
      case REPORT -> {
        if (!reportDue()) {
          throw ReportNotDueException.of(this);
        }
      }
    }
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> reviewedSteps(CooldownReviewAction action, Clock clock) {
    requireReviewable(action.kind());
    if (action.kind() != CooldownReviewAction.Kind.REPORT
      && !Objects.equals(action.screeningReference(), heldScreeningReference().orElse(null))) {
      throw ConcurrentChangeException.ofCooldownDepositScreening(publicId);
    }
    if (action.kind() == CooldownReviewAction.Kind.RESCREEN && !action.rescreened()) {
      throw RescreenNotOfferedException.of(this);
    }
    var added = new ArrayList<>(reviewActions);
    added.add(action);
    var recorded = toBuilder().reviewActions(added)
      .delayed(action.kind() != CooldownReviewAction.Kind.REPORT ? false : delayed).build();
    var operator = new UserDetails(action.operator());
    return List.of(deposit -> switch (action.kind()) {
      case REFUND -> recorded.changeState(action.rescreened() ? Status.SCREENING_TRIGGERED : Status.REFUND_DECIDED,
        operator, action.reason(), clock);
      case KEEP -> recorded.changeState(Status.KEPT, operator, action.reason(), clock);
      case RESCREEN -> recorded.changeState(Status.SCREENING_TRIGGERED, operator, action.reason(), clock);
      case REPORT -> new ExtraDepositChange(recorded, null);
    });
  }

  public boolean isReportedDropped() {
    return droppedAt != null;
  }

  public boolean isReturnable() {
    return !isReportedDropped() && !wasClosed() && pendingOrder().isEmpty()
      && POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(getCurrentState()) && !awaitsScreening();
  }

  private boolean awaitsScreening() {
    return isScreened() && !wasClosed() && getCurrentState() == Status.DEPOSIT_POSTING_COMPLETED;
  }

  public boolean isConfirmed() {
    return confirmations >= requiredConfirmations;
  }

  public Optional<RecordWriteOff> dropLoss() {
    if (!isReportedDropped() || depositReturn == null || depositReturn.state() != TransferState.COMPLETED) {
      return Optional.empty();
    }
    return Optional.of(new RecordWriteOff(exchangeId + ":" + REFERENCE_MARK + referenceHash() + ":" + DROPPED_ORIGIN,
      exchangeId, null, amount, LedgerAccount.CUSTODY, DROPPED_AFTER_RETURN));
  }

  public boolean returnWasSent() {
    return depositReturn != null && depositReturn.state() != TransferState.FAILED;
  }

  public Optional<ExtraDepositOrder> pendingOrder() {
    return orders.stream().filter(order -> !order.carriedOut()).findFirst();
  }

  public Optional<Step> awaitedStep() {
    return Step.awaitedIn(getCurrentState());
  }

  public Optional<String> awaitedReference() {
    return awaitedStep().map(this::referenceOf);
  }

  public boolean offersRetry() {
    return REFUSED_POSTINGS.contains(getCurrentState()) || FAILED_HOLDING_TRANSFERS.contains(getCurrentState())
      || getCurrentState() == Status.REFUND_SCREENING_FAILED
      || ((delayed || wasClosed()) && awaitedStep().isPresent());
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> reportedSteps(SeenDeposit seen, Clock clock) {
    if (getCurrentState() == Status.CLOSED && closedWhileConfirming()
      && seen.confirmations() >= requiredConfirmations) {
      return List.of(deposit -> deposit.toBuilder().confirmations(seen.confirmations()).build()
        .changeState(Status.DEPOSIT_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, LATE_CONFIRMATION, clock));
    }
    if (getCurrentState() != Status.CONFIRMING || seen.confirmations() <= confirmations) {
      return List.of();
    }
    return List.of(deposit -> new ExtraDepositChange(deposit.toBuilder().confirmations(seen.confirmations()).build(),
      null));
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> droppedSteps(Clock clock) {
    if (isReportedDropped()) {
      return List.of();
    }
    var at = clock.instant().truncatedTo(ChronoUnit.MICROS);
    if (getCurrentState() == Status.CONFIRMING) {
      return List.of(deposit -> deposit.toBuilder().droppedAt(at).build().changeState(Status.DROPPED,
        UserDetails.SYSTEM_USER, DROPPED_REASON, clock));
    }
    if (getCurrentState() == Status.CLOSED) {
      var next = closedWhileConfirming() ? Status.DROPPED : Status.DROP_POSTING_TRIGGERED;
      return List.of(deposit -> deposit.toBuilder().droppedAt(at).build().changeState(next, UserDetails.SYSTEM_USER,
        DROPPED_REASON, clock));
    }
    if (wasClosed() && getCurrentState() == Status.DEPOSIT_POSTING_FAILED) {
      return List.of(deposit -> deposit.toBuilder().droppedAt(at).build().changeState(Status.DROPPED,
        UserDetails.SYSTEM_USER, DROPPED_REASON, clock));
    }
    return List.of(deposit -> new ExtraDepositChange(deposit.toBuilder().droppedAt(at).build(), null));
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> dueSteps(@Nullable String refundAddress, Clock clock) {
    var status = getCurrentState();
    var steps = new ArrayList<Function<ExtraDeposit, ExtraDepositChange>>();
    if (status == Status.CONFIRMING && isConfirmed()) {
      steps.add(deposit -> deposit.carriedOutAll().changeState(Status.CONFIRMED, UserDetails.SYSTEM_USER, null,
        clock));
      steps.add(deposit -> deposit.changeState(Status.DEPOSIT_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null,
        clock));
      return List.copyOf(steps);
    }
    if (status == Status.CONFIRMED) {
      return List.of(deposit -> deposit.isReportedDropped()
        ? deposit.changeState(Status.DROPPED, UserDetails.SYSTEM_USER, DROPPED_REASON, clock)
        : deposit.changeState(Status.DEPOSIT_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock));
    }
    if (isReportedDropped() && status == Status.DEPOSIT_POSTING_FAILED) {
      return List.of(deposit -> deposit.changeState(Status.DROPPED, UserDetails.SYSTEM_USER, DROPPED_REASON, clock));
    }
    if (isReportedDropped() && (POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(status) || SCREENING.contains(status)
      || REVIEWED.contains(status) || failedMoveLeftTheCoins()
      || (REFUND_SCREENING.contains(status) && !movedToHolding()))) {
      return List.of(deposit -> deposit.carriedOutAll().changeState(Status.DROP_POSTING_TRIGGERED,
        UserDetails.SYSTEM_USER, DROPPED_REASON, clock));
    }
    if (awaitsScreening()) {
      return List.of(deposit -> deposit.changeState(Status.SCREENING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock));
    }
    if (kind == Kind.COOLDOWN && REFUND_DUE.contains(status)) {
      return List.of(deposit -> refundAddress == null
        ? deposit.refunded(null, RefundFeeQuote.NOT_READ, clock)
        : deposit.refundScreened(refundAddress, UserDetails.SYSTEM_USER, null, clock));
    }
    if (kind == Kind.COOLDOWN && refundAddress != null && pendingOrder().isEmpty()
      && (status == Status.REFUND_ADDRESS_MISSING || status == Status.HOLDING_POSTING_COMPLETED
        || (screensRefundAddress() && !screenedAddressIs(refundAddress)))) {
      return List.of(deposit -> deposit.refundScreened(refundAddress, UserDetails.SYSTEM_USER, null, clock));
    }
    var pending = pendingOrder();
    if (pending.isEmpty()) {
      return List.of();
    }
    var order = pending.get();
    return List.of(deposit -> deposit.carryOut(order, refundAddress, clock));
  }

  private boolean screenedAddressIs(String address) {
    return refundScreening != null && refundScreening.address().equals(address);
  }

  private ExtraDepositChange refundScreened(String refundAddress, UserDetails by, @Nullable String reason,
    Clock clock) {
    var number = timesEntered(Status.REFUND_SCREENING_TRIGGERED) + 1;
    var screening = RefundScreening.requested(number, referenceOf(Step.ADDRESS, number), refundAddress);
    return toBuilder().delayed(false).refundScreening(screening).build()
      .changeState(Status.REFUND_SCREENING_TRIGGERED, by, reason, clock);
  }

  private ExtraDepositChange carryOut(ExtraDepositOrder order, @Nullable String refundAddress, Clock clock) {
    var done = withOrderCarriedOut(order);
    var operator = new UserDetails(order.operator());
    return switch (order.kind()) {
      case RETURN -> POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(getCurrentState())
        ? done.withReturnFor(order).changeState(Status.RETURN_TRIGGERED, operator, order.reason(), clock)
        : new ExtraDepositChange(done, null);
      case CLOSE -> POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(getCurrentState())
        || getCurrentState() == Status.HOLDING_MOVE_FAILED || getCurrentState() == Status.CONFIRMING
          ? done.changeState(Status.CLOSED, operator, order.reason(), clock)
          : new ExtraDepositChange(done, null);
      case RETRY -> done.retried(operator, order.reason(), refundAddress, clock);
    };
  }

  private boolean failedMoveLeftTheCoins() {
    return getCurrentState() == Status.HOLDING_MOVE_FAILED
      && (holdingMove == null || holdingMove.state() == TransferState.FAILED);
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> holdingMoveSteps(@Nullable String refundAddress,
    RefundFeeQuote fee, Clock clock) {
    if (kind != Kind.COOLDOWN || getCurrentState() != Status.REFUND_ADDRESS_MISSING || isReportedDropped()
      || pendingOrder().isPresent()) {
      return List.of();
    }
    if (refundAddress != null) {
      return List.of(deposit -> deposit.refundScreened(refundAddress, UserDetails.SYSTEM_USER, null, clock));
    }
    return List.of(deposit -> deposit.movedToHolding(fee, clock));
  }

  private ExtraDepositChange movedToHolding(RefundFeeQuote quote, Clock clock) {
    var withheld = new CryptoAmount(BigDecimal.ZERO, amount.asset());
    if (amount.asset().paysItsOwnNetworkFee()) {
      var fee = readFee(quote, "move");
      if (fee == null) {
        return changeState(Status.HOLDING_MOVE_FAILED, UserDetails.SYSTEM_USER, NO_MOVE_FEE, clock);
      }
      if (!amount.isGreaterThan(new CryptoAmount(fee.value().add(fee.value()), fee.asset()))) {
        return changeState(Status.NOTHING_TO_REFUND, UserDetails.SYSTEM_USER, TOO_SMALL_TO_MOVE, clock);
      }
      withheld = fee;
    }
    var move = ExtraDepositHoldingTransfer.requested(timesEntered(Status.HOLDING_MOVE_TRIGGERED) + 1, null,
      CryptoAmount.difference(amount, withheld), withheld);
    return toBuilder().holdingMove(move).build().changeState(Status.HOLDING_MOVE_TRIGGERED, UserDetails.SYSTEM_USER,
      null, clock);
  }

  private ExtraDepositChange claimed(String refundAddress, RefundFeeQuote quote, Clock clock) {
    var moved = Objects.requireNonNull(holdingMove, "a deposit in the holding wallet").amount();
    var withheld = new CryptoAmount(BigDecimal.ZERO, moved.asset());
    if (moved.asset().paysItsOwnNetworkFee()) {
      var fee = readFee(quote, "refund from the holding wallet");
      if (fee == null) {
        return changeState(Status.HOLDING_REFUND_FAILED, UserDetails.SYSTEM_USER, NO_CLAIM_FEE, clock);
      }
      if (!moved.isGreaterThan(fee)) {
        return changeState(Status.NOTHING_TO_REFUND, UserDetails.SYSTEM_USER, TOO_SMALL_TO_CLAIM, clock);
      }
      withheld = fee;
    }
    var refund = ExtraDepositHoldingTransfer.requested(timesEntered(Status.HOLDING_REFUND_TRIGGERED) + 1,
      refundAddress, CryptoAmount.difference(moved, withheld), withheld);
    return toBuilder().holdingRefund(refund).build().changeState(Status.HOLDING_REFUND_TRIGGERED,
      UserDetails.SYSTEM_USER, null, clock);
  }

  private @Nullable CryptoAmount readFee(RefundFeeQuote quote, String what) {
    if (quote.reading() == RefundFeeQuote.Reading.NOT_READ) {
      throw new IllegalStateException("The %s of extra deposit %s needs its fee estimate read".formatted(what,
        publicId));
    }
    var fee = quote.fee();
    if (fee != null && fee.asset() != amount.asset()) {
      throw new IllegalArgumentException("A %s %s's fee is in %s, got %s".formatted(amount.asset(), what,
        amount.asset(), fee));
    }
    return fee;
  }

  private ExtraDepositChange refunded(@Nullable String refundAddress, RefundFeeQuote quote, Clock clock) {
    if (refundAddress == null) {
      var since = awaitingAddressSince != null
        ? awaitingAddressSince
        : clock.instant().truncatedTo(ChronoUnit.MICROS);
      return toBuilder().awaitingAddressSince(since).build().changeState(Status.REFUND_ADDRESS_MISSING,
        UserDetails.SYSTEM_USER, NO_REFUND_ADDRESS, clock);
    }
    var withheld = new CryptoAmount(BigDecimal.ZERO, amount.asset());
    if (amount.asset().paysItsOwnNetworkFee()) {
      if (quote.reading() == RefundFeeQuote.Reading.NOT_READ) {
        throw new IllegalStateException("The refund of extra deposit %s needs its fee estimate read"
          .formatted(publicId));
      }
      var fee = quote.fee();
      if (fee == null) {
        return changeState(Status.REFUND_UNAVAILABLE, UserDetails.SYSTEM_USER, NO_FEE_ESTIMATE, clock);
      }
      if (fee.asset() != amount.asset()) {
        throw new IllegalArgumentException("A %s refund's fee is in %s, got %s".formatted(amount.asset(),
          amount.asset(), fee));
      }
      if (!amount.isGreaterThan(fee)) {
        return changeState(Status.REFUND_UNAVAILABLE, UserDetails.SYSTEM_USER, FEE_NOT_BELOW, clock);
      }
      withheld = fee;
    }
    var refund = new ExtraDepositReturn(returnAttempt() + 1, publicId.toString(), refundAddress,
      CryptoAmount.difference(amount, withheld), withheld, TransferState.REQUESTED, null, null);
    return toBuilder().depositReturn(refund).build().changeState(Status.RETURN_TRIGGERED, UserDetails.SYSTEM_USER,
      null, clock);
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> screenedSteps(String reference, ScreeningDecision decision,
    @Nullable String refundAddress, RefundFeeQuote fee, Clock clock) {
    if (awaitsRefundScreening(reference, refundAddress)) {
      return refundScreenedSteps(decision, Objects.requireNonNull(refundAddress), fee, clock);
    }
    if (getCurrentState() != Status.SCREENING_TRIGGERED || !isScreeningReference(reference)) {
      return List.of();
    }
    var next = decision == ScreeningDecision.PROCEED ? Status.SCREENING_COMPLETED : Status.SCREENING_HELD;
    var reason = switch (decision) {
      case PROCEED -> null;
      case HOLD -> SCREENING_HOLDS;
      case REFUSE -> SCREENING_REFUSES;
    };
    var heldBy = next == Status.SCREENING_HELD ? reference : heldOn;
    return List.of(deposit -> deposit.toBuilder().delayed(false).heldOn(heldBy).build().changeState(next,
      UserDetails.SYSTEM_USER, reason, clock));
  }

  private List<Function<ExtraDeposit, ExtraDepositChange>> refundScreenedSteps(ScreeningDecision decision,
    String refundAddress, RefundFeeQuote fee, Clock clock) {
    var decided = toBuilder().delayed(false)
      .refundScreening(Objects.requireNonNull(refundScreening, "a refund screening").decided(decision)).build();
    if (decision != ScreeningDecision.PROCEED) {
      var reason = decision == ScreeningDecision.HOLD ? REFUND_SCREENING_HOLDS : REFUND_SCREENING_REFUSES;
      return List.of(deposit -> decided.changeState(Status.REFUND_SCREENING_FAILED, UserDetails.SYSTEM_USER, reason,
        clock));
    }
    return List.of(
      deposit -> decided.changeState(Status.REFUND_SCREENING_COMPLETED, UserDetails.SYSTEM_USER, null, clock),
      deposit -> deposit.refundedAfterScreening(refundAddress, fee, clock));
  }

  private ExtraDepositChange refundedAfterScreening(String refundAddress, RefundFeeQuote fee, Clock clock) {
    if (dropLeavesTheCoinsHere()) {
      return changeState(Status.DROP_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, DROPPED_REASON, clock);
    }
    return movedToHolding() ? claimed(refundAddress, fee, clock) : refunded(refundAddress, fee, clock);
  }

  private boolean isScreeningReference(String reference) {
    var asked = timesEntered(Status.SCREENING_TRIGGERED);
    for (var number = askedBeforeTheLatestHold() + 1; number <= asked; number++) {
      if (referenceOf(Step.SCREENING, number).equals(reference)) {
        return true;
      }
    }
    return false;
  }

  private int askedBeforeTheLatestHold() {
    var asked = 0;
    var beforeHold = 0;
    for (var entry : statusHistory) {
      if (entry.status() == Status.SCREENING_TRIGGERED) {
        asked++;
      } else if (entry.status() == Status.SCREENING_HELD) {
        beforeHold = asked;
      }
    }
    return beforeHold;
  }

  private ExtraDepositChange retried(UserDetails operator, String reason, @Nullable String refundAddress,
    Clock clock) {
    var status = getCurrentState();
    return switch (status) {
      case SCREENING_TRIGGERED -> delayed
        ? toBuilder().delayed(false).build().changeState(Status.SCREENING_TRIGGERED, operator, reason, clock)
        : new ExtraDepositChange(this, null);
      case REFUND_SCREENING_TRIGGERED, REFUND_SCREENING_FAILED -> status == Status.REFUND_SCREENING_FAILED || delayed
        ? refundScreened(Objects.requireNonNullElse(refundAddress,
          Objects.requireNonNull(refundScreening, "a refund screening").address()), operator, reason, clock)
        : new ExtraDepositChange(this, null);
      case DEPOSIT_POSTING_FAILED -> changeState(Status.DEPOSIT_POSTING_TRIGGERED, operator, reason, clock);
      case RETURN_POSTING_FAILED -> changeState(Status.RETURN_POSTING_TRIGGERED, operator, reason, clock);
      case RETURN_FEE_POSTING_FAILED -> changeState(Status.RETURN_FEE_POSTING_TRIGGERED, operator, reason, clock);
      case DROP_POSTING_FAILED -> changeState(Status.DROP_POSTING_TRIGGERED, operator, reason, clock);
      case HOLDING_POSTING_FAILED -> changeState(Status.HOLDING_POSTING_TRIGGERED, operator, reason, clock);
      case HOLDING_REFUND_POSTING_FAILED -> changeState(Status.HOLDING_REFUND_POSTING_TRIGGERED, operator, reason,
        clock);
      case HOLDING_MOVE_FAILED -> changeState(Status.REFUND_ADDRESS_MISSING, operator, reason, clock);
      case HOLDING_REFUND_FAILED -> changeState(Status.HOLDING_POSTING_COMPLETED, operator, reason, clock);
      default -> {
        if (!(delayed || wasClosed()) || awaitedStep().isEmpty()) {
          yield new ExtraDepositChange(this, null);
        }
        var again = toBuilder().delayed(false).build();
        yield new ExtraDepositChange(again, requestFor(again, again.getCurrentState()));
      }
    };
  }

  private boolean closableWhileConfirming(boolean cooldownEnded) {
    return cooldownEnded && getCurrentState() == Status.CONFIRMING && !isConfirmed() && !isReportedDropped()
      && pendingOrder().isEmpty();
  }

  private boolean closableAfterAFailedMove() {
    return getCurrentState() == Status.HOLDING_MOVE_FAILED && !isReportedDropped() && pendingOrder().isEmpty();
  }

  private ExtraDeposit withOrderCarriedOut(ExtraDepositOrder order) {
    var updated = orders.stream().map(each -> each.equals(order) ? each.done() : each).toList();
    return toBuilder().orders(updated).build();
  }

  private ExtraDeposit carriedOutAll() {
    return toBuilder().orders(orders.stream().map(ExtraDepositOrder::done).toList()).build();
  }

  private ExtraDeposit withReturnFor(ExtraDepositOrder order) {
    var withheld = withheldFor(order.feeEstimate());
    var sent = CryptoAmount.difference(amount, withheld);
    var attempt = returnAttempt() + 1;
    return toBuilder().depositReturn(new ExtraDepositReturn(attempt, order.idempotencyKey(),
      Objects.requireNonNull(order.destinationAddress(), "a return's destination"), sent, withheld,
      TransferState.REQUESTED, null, null)).build();
  }

  private CryptoAmount withheldFor(@Nullable CryptoAmount feeEstimate) {
    if (!amount.asset().paysItsOwnNetworkFee()) {
      return new CryptoAmount(BigDecimal.ZERO, amount.asset());
    }
    var fee = Objects.requireNonNull(feeEstimate, "A BTC or ETH return needs a fee estimate");
    if (fee.asset() != amount.asset()) {
      throw new IllegalArgumentException("A %s return's fee is in %s, got %s".formatted(amount.asset(),
        amount.asset(), fee));
    }
    if (!amount.isGreaterThan(fee)) {
      throw DepositBelowNetworkFeeException.ofExtraDeposit(publicId, amount, fee);
    }
    return fee;
  }

  public ExtraDeposit ordered(ExtraDepositOrder order, boolean cooldownEnded) {
    if (isReplayOf(order)) {
      return this;
    }
    switch (order.kind()) {
      case RETURN -> {
        if (!isReturnable()) {
          throw ExtraDepositNotActionableException.of(this, order.kind());
        }
        withheldFor(order.feeEstimate());
      }
      case CLOSE -> {
        if (!isReturnable() && !closableAfterAFailedMove() && !closableWhileConfirming(cooldownEnded)) {
          throw ExtraDepositNotActionableException.of(this, order.kind());
        }
      }
      case RETRY -> {
        if (pendingOrder().isPresent() || !offersRetry()) {
          throw ExtraDepositRetryNotOfferedException.of(this);
        }
      }
    }
    var added = new ArrayList<>(orders);
    added.add(order);
    return toBuilder().orders(added).build();
  }

  public boolean hasOrderKeyed(String idempotencyKey) {
    return orders.stream().anyMatch(each -> each.idempotencyKey().equals(idempotencyKey));
  }

  public boolean isReplayOf(ExtraDepositOrder order) {
    var earlier = orders.stream().filter(each -> each.idempotencyKey().equals(order.idempotencyKey())).findFirst();
    if (earlier.isEmpty()) {
      return false;
    }
    if (!earlier.get().sameAs(order)) {
      throw IdempotencyException.extraDepositKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> postedSteps(String reference, PostingOutcome outcome,
    Clock clock) {
    var step = awaitedStep();
    if (step.isEmpty() || step.get().kind() != ExtraDepositWaitKind.POSTING
      || !referenceOf(step.get()).equals(reference)) {
      return List.of();
    }
    var posted = outcome == PostingOutcome.POSTED;
    var next = switch (step.get()) {
      case DEPOSIT -> posted ? Status.DEPOSIT_POSTING_COMPLETED : Status.DEPOSIT_POSTING_FAILED;
      case RETURNED -> posted ? Status.RETURN_POSTING_COMPLETED : Status.RETURN_POSTING_FAILED;
      case FEE -> posted ? Status.RETURN_FEE_POSTING_COMPLETED : Status.RETURN_FEE_POSTING_FAILED;
      case DROPPED -> posted ? Status.DROP_POSTING_COMPLETED : Status.DROP_POSTING_FAILED;
      case HELD -> posted ? Status.HOLDING_POSTING_COMPLETED : Status.HOLDING_POSTING_FAILED;
      case CLAIMED -> posted ? Status.HOLDING_REFUND_POSTING_COMPLETED : Status.HOLDING_REFUND_POSTING_FAILED;
      case RETURN, HOLD, CLAIM -> throw new IllegalStateException("A transfer is not a Posting");
      case SCREENING, ADDRESS -> throw new IllegalStateException("A screening is not a Posting");
    };
    var steps = new ArrayList<Function<ExtraDeposit, ExtraDepositChange>>();
    steps.add(deposit -> deposit.toBuilder().delayed(false).build().changeState(next, UserDetails.SYSTEM_USER,
      posted ? null : REFUSED, clock));
    if (next == Status.DEPOSIT_POSTING_FAILED && wasClosed() && isReportedDropped()) {
      steps.add(deposit -> deposit.changeState(Status.DROPPED, UserDetails.SYSTEM_USER, DROPPED_REASON, clock));
    }
    return List.copyOf(steps);
  }

  public List<Function<ExtraDeposit, ExtraDepositChange>> transferSteps(String reference, TransferResult result,
    Clock clock) {
    var step = awaitedStep();
    if (step.isEmpty() || step.get().kind() != ExtraDepositWaitKind.TRANSFER
      || !referenceOf(step.get()).equals(reference)) {
      return List.of();
    }
    if (step.get() == Step.HOLD) {
      return holdingTransferSteps(toBuilder().delayed(false).holdingMove(Objects.requireNonNull(holdingMove,
        "a move in flight").settled(result)).build(), result, Status.HOLDING_MOVE_COMPLETED,
        Status.HOLDING_POSTING_TRIGGERED, Status.HOLDING_MOVE_FAILED, "custody-service reports the move failed", clock);
    }
    if (step.get() == Step.CLAIM) {
      return holdingTransferSteps(toBuilder().delayed(false).holdingRefund(Objects.requireNonNull(holdingRefund,
        "a refund in flight").settled(result)).build(), result, Status.HOLDING_REFUND_COMPLETED,
        Status.HOLDING_REFUND_POSTING_TRIGGERED, Status.HOLDING_REFUND_FAILED,
        "custody-service reports the refund from the holding wallet failed", clock);
    }
    var settled = toBuilder().delayed(false)
      .depositReturn(Objects.requireNonNull(depositReturn, "a return in flight").settled(result)).build();
    if (result.outcome() == TransferOutcome.COMPLETED) {
      return List.of(deposit -> settled.changeState(Status.RETURN_COMPLETED, UserDetails.SYSTEM_USER, null, clock),
        deposit -> deposit.changeState(Status.RETURN_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock));
    }
    var failed = new ArrayList<Function<ExtraDeposit, ExtraDepositChange>>();
    failed.add(deposit -> settled.changeState(Status.RETURN_FAILED, UserDetails.SYSTEM_USER,
      "custody-service reports the return failed", clock));
    var fee = result.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      failed.add(deposit -> deposit.changeState(Status.RETURN_FEE_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null,
        clock));
    }
    return List.copyOf(failed);
  }

  private static List<Function<ExtraDeposit, ExtraDepositChange>> holdingTransferSteps(ExtraDeposit settled,
    TransferResult result, Status completed, Status posting, Status failed, String failure, Clock clock) {
    if (result.outcome() == TransferOutcome.COMPLETED) {
      return List.of(deposit -> settled.changeState(completed, UserDetails.SYSTEM_USER, null, clock),
        deposit -> deposit.changeState(posting, UserDetails.SYSTEM_USER, null, clock));
    }
    return List.of(deposit -> settled.changeState(failed, UserDetails.SYSTEM_USER, failure, clock));
  }

  public ExtraDepositChange timedOut(String reference) {
    if (delayed || awaitedReference().filter(reference::equals).isEmpty()) {
      return new ExtraDepositChange(this, null);
    }
    return new ExtraDepositChange(toBuilder().delayed(true).build(), null);
  }

  private ExtraDepositChange changeState(Status next, UserDetails by, @Nullable String reason, Clock clock) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(ExtraDepositHistory.newStatus(next, by, reason, clock));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new ExtraDepositChange(changed, action.apply(changed));
  }

  private static @Nullable StateChangedEvent requestFor(ExtraDeposit deposit, Status status) {
    return switch (status) {
      case DEPOSIT_POSTING_TRIGGERED -> depositPostingRequest(deposit);
      case SCREENING_TRIGGERED -> screeningRequest(deposit);
      case REFUND_SCREENING_TRIGGERED -> refundScreeningRequest(deposit);
      case RETURN_TRIGGERED -> returnRequest(deposit);
      case RETURN_POSTING_TRIGGERED -> returnPostingRequest(deposit);
      case RETURN_FEE_POSTING_TRIGGERED -> feePostingRequest(deposit);
      case DROP_POSTING_TRIGGERED -> dropPostingRequest(deposit);
      case HOLDING_MOVE_TRIGGERED -> holdingMoveRequest(deposit);
      case HOLDING_POSTING_TRIGGERED -> holdingPostingRequest(deposit);
      case HOLDING_REFUND_TRIGGERED -> holdingRefundRequest(deposit);
      case HOLDING_REFUND_POSTING_TRIGGERED -> holdingRefundPostingRequest(deposit);
      default -> null;
    };
  }

  private static StateChangedEvent depositPostingRequest(ExtraDeposit deposit) {
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.DEPOSIT),
      DEPOSIT_RECEIVED, List.of(
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, deposit.amount()),
        new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, deposit.amount())));
  }

  private static StateChangedEvent screeningRequest(ExtraDeposit deposit) {
    return new DepositScreeningRequested(deposit.exchangeId(), deposit.referenceOf(Step.SCREENING),
      deposit.depositAddress(), deposit.transactionHash(), deposit.amount());
  }

  private static StateChangedEvent refundScreeningRequest(ExtraDeposit deposit) {
    var screening = Objects.requireNonNull(deposit.refundScreening(), "a refund screening to request");
    return new AddressScreeningRequested(deposit.exchangeId(), screening.reference(), deposit.amount().asset(),
      screening.address());
  }

  private static StateChangedEvent dropPostingRequest(ExtraDeposit deposit) {
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.DROPPED),
      DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, deposit.amount()),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, deposit.amount())));
  }

  private static StateChangedEvent feePostingRequest(ExtraDeposit deposit) {
    var returned = Objects.requireNonNull(deposit.depositReturn(), "a failed return");
    var fee = Objects.requireNonNull(returned.networkFee(), "A fee Posting needs the fee paid");
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.FEE), RETURN_FAILED_FEE,
      List.of(
        new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, fee)));
  }

  private static StateChangedEvent returnRequest(ExtraDeposit deposit) {
    var asked = Objects.requireNonNull(deposit.depositReturn(), "a return to request");
    return new ExtraDepositReturnRequested(deposit.exchangeId(), deposit.referenceOf(Step.RETURN),
      deposit.transferId(), deposit.depositAddress(), asked.destinationAddress(), asked.amount());
  }

  private static StateChangedEvent returnPostingRequest(ExtraDeposit deposit) {
    var returned = Objects.requireNonNull(deposit.depositReturn(), "a completed return");
    var entries = new ArrayList<PostingEntry>();
    entries.add(new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, deposit.amount()));
    entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, returned.amount()));
    if (returned.withheld().value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, returned.withheld()));
    }
    var fee = returned.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee));
      entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, fee));
    }
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.RETURNED),
      DEPOSIT_RETURNED, entries);
  }

  private static StateChangedEvent holdingMoveRequest(ExtraDeposit deposit) {
    var move = Objects.requireNonNull(deposit.holdingMove(), "a move to request");
    return new HoldingMoveRequested(deposit.exchangeId(), deposit.referenceOf(Step.HOLD), move.amount());
  }

  private static StateChangedEvent holdingPostingRequest(ExtraDeposit deposit) {
    var move = Objects.requireNonNull(deposit.holdingMove(), "a completed move");
    var entries = new ArrayList<PostingEntry>();
    entries.add(new PostingEntry(LedgerAccount.HOLDING_WALLET, EntrySide.DEBIT, move.amount()));
    entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, move.amount()));
    if (move.withheld().value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, move.withheld()));
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, move.withheld()));
    }
    var fee = move.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee));
      entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, fee));
    }
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.HELD), DEPOSIT_MOVED,
      entries);
  }

  private static StateChangedEvent holdingRefundRequest(ExtraDeposit deposit) {
    var refund = Objects.requireNonNull(deposit.holdingRefund(), "a refund to request");
    return new RefundRequested(deposit.exchangeId(), deposit.referenceOf(Step.CLAIM), refund.amount(),
      Objects.requireNonNull(refund.destinationAddress(), "a refund's destination"), true);
  }

  private static StateChangedEvent holdingRefundPostingRequest(ExtraDeposit deposit) {
    var moved = Objects.requireNonNull(deposit.holdingMove(), "a deposit in the holding wallet");
    var refund = Objects.requireNonNull(deposit.holdingRefund(), "a completed refund");
    var entries = new ArrayList<PostingEntry>();
    entries.add(new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, moved.amount()));
    entries.add(new PostingEntry(LedgerAccount.HOLDING_WALLET, EntrySide.CREDIT, refund.amount()));
    if (refund.withheld().value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, refund.withheld()));
    }
    var fee = refund.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee));
      entries.add(new PostingEntry(LedgerAccount.HOLDING_WALLET, EntrySide.CREDIT, fee));
    }
    return new ExtraDepositPostingRequested(deposit.exchangeId(), deposit.referenceOf(Step.CLAIMED), DEPOSIT_CLAIMED,
      entries);
  }
}
