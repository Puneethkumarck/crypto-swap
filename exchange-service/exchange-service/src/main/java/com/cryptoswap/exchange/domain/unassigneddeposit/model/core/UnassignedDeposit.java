package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.PostingRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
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
public record UnassignedDeposit(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  String transferId,
  String depositAddress,
  String transactionHash,
  CryptoAmount amount,
  int confirmations,
  int requiredConfirmations,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  @Nullable DepositReturn depositReturn,
  List<ReturnOrder> returnOrders,
  List<PostingRetry> postingRetries,
  List<StatusHistory> statusHistory) implements StateProvider<UnassignedDeposit.Status> {

  public static final int KEY_LENGTH = 40;
  public static final String DEPOSIT_RECEIVED = "Unassigned deposit received";
  public static final String DEPOSIT_RETURNED = "Unassigned deposit returned";
  public static final String DEPOSIT_DROPPED = "Unassigned deposit dropped";
  public static final String DEPOSIT_RETURN_FAILED = "Unassigned deposit return failed";
  public static final String DROPPED_AFTER_RETURN = "Unassigned deposit dropped after its return was sent";
  private static final String DROPPED_ORIGIN = "DROPPED";
  private static final String DROPPED_REASON = "The custody vendor reports the transfer dropped";
  private static final String DEPOSIT_DROPPED_SEGMENT = "DEPOSIT_DROPPED";

  public enum Status {
    CONFIRMING, CONFIRMED, DROPPED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, RETURN_TRIGGERED, RETURN_COMPLETED, RETURN_FAILED, RETURN_POSTING_TRIGGERED, RETURN_POSTING_COMPLETED, RETURN_POSTING_FAILED, DROP_POSTING_TRIGGERED, DROP_POSTING_COMPLETED, DROP_POSTING_FAILED, RETURN_FEE_POSTING_TRIGGERED, RETURN_FEE_POSTING_COMPLETED, RETURN_FEE_POSTING_FAILED
  }

  private static final Set<Status> RETURN_WENT_OUT = EnumSet.of(Status.RETURN_COMPLETED,
    Status.RETURN_POSTING_TRIGGERED, Status.RETURN_POSTING_COMPLETED, Status.RETURN_POSTING_FAILED);
  private static final Set<Status> POSTED_WITH_NO_RETURN_IN_FLIGHT = EnumSet.of(Status.DEPOSIT_POSTING_COMPLETED,
    Status.RETURN_FAILED, Status.RETURN_FEE_POSTING_COMPLETED);

  // @formatter:off
  static final StateMachine<Status, UnassignedDeposit> STATE_MACHINE = StateMachine.<Status, UnassignedDeposit>builder()
    .withExceptionProvider(UnassignedDepositStateMachineException::new)
    .withTransitionsFrom(Status.CONFIRMING, Set.of(Status.CONFIRMED, Status.DROPPED), StateMachine.noAction())
    .withTransition(Status.CONFIRMED, Status.DEPOSIT_POSTING_TRIGGERED, UnassignedDeposit::depositPostingRequest)
    .withTransitionsFrom(Status.DEPOSIT_POSTING_TRIGGERED,
      Set.of(Status.DEPOSIT_POSTING_COMPLETED, Status.DEPOSIT_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.DEPOSIT_POSTING_FAILED, Status.DEPOSIT_POSTING_TRIGGERED,
      UnassignedDeposit::depositPostingRequest)
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.RETURN_TRIGGERED, UnassignedDeposit::returnRequest)
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.DROP_POSTING_TRIGGERED,
      UnassignedDeposit::dropPostingRequest)
    .withTransitionsFrom(Status.DROP_POSTING_TRIGGERED,
      Set.of(Status.DROP_POSTING_COMPLETED, Status.DROP_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.DROP_POSTING_FAILED, Status.DROP_POSTING_TRIGGERED, UnassignedDeposit::dropPostingRequest)
    .withTransition(Status.RETURN_FAILED, Status.RETURN_TRIGGERED, UnassignedDeposit::returnRequest)
    .withTransition(Status.RETURN_FAILED, Status.RETURN_FEE_POSTING_TRIGGERED,
      UnassignedDeposit::returnFeePostingRequest)
    .withTransitionsFrom(Status.RETURN_FEE_POSTING_TRIGGERED,
      Set.of(Status.RETURN_FEE_POSTING_COMPLETED, Status.RETURN_FEE_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.RETURN_FEE_POSTING_COMPLETED, Status.RETURN_TRIGGERED, UnassignedDeposit::returnRequest)
    .withTransition(Status.RETURN_FEE_POSTING_FAILED, Status.RETURN_FEE_POSTING_TRIGGERED,
      UnassignedDeposit::returnFeePostingRequest)
    .withTransition(Status.RETURN_FAILED, Status.DROP_POSTING_TRIGGERED, UnassignedDeposit::dropPostingRequest)
    .withTransition(Status.RETURN_FEE_POSTING_COMPLETED, Status.DROP_POSTING_TRIGGERED,
      UnassignedDeposit::dropPostingRequest)
    .withTransition(Status.RETURN_TRIGGERED, Status.RETURN_COMPLETED, StateMachine.noAction())
    .withTransition(Status.RETURN_TRIGGERED, Status.RETURN_FAILED, StateMachine.noAction())
    .withTransition(Status.RETURN_COMPLETED, Status.RETURN_POSTING_TRIGGERED, UnassignedDeposit::returnPostingRequest)
    .withTransitionsFrom(Status.RETURN_POSTING_TRIGGERED,
      Set.of(Status.RETURN_POSTING_COMPLETED, Status.RETURN_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.RETURN_POSTING_FAILED, Status.RETURN_POSTING_TRIGGERED,
      UnassignedDeposit::returnPostingRequest)
    .build();
  // @formatter:on

  public UnassignedDeposit {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(firstSeenAt, "firstSeenAt");
    returnOrders = List.copyOf(Objects.requireNonNull(returnOrders, "returnOrders"));
    postingRetries = List.copyOf(Objects.requireNonNull(postingRetries, "postingRetries"));
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("An unassigned deposit has at least one status");
    }
    if (depositAddress.isBlank()) {
      throw new IllegalArgumentException("An unassigned deposit has a Deposit Address");
    }
  }

  public static UnassignedDepositChangeResult createNew(String depositAddress, SeenDeposit deposit,
    int requiredConfirmations, Clock clock) {
    var created = UnassignedDeposit.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getRandomBased())
      .version(null)
      .transferId(deposit.transferId())
      .depositAddress(depositAddress)
      .transactionHash(deposit.transactionHash())
      .amount(deposit.amount())
      .confirmations(deposit.confirmations())
      .requiredConfirmations(requiredConfirmations)
      .firstSeenAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .droppedAt(null)
      .depositReturn(null)
      .returnOrders(List.of())
      .postingRetries(List.of())
      .statusHistory(List.of(StatusHistory.newStatus(Status.CONFIRMING, UserDetails.SYSTEM_USER, null, clock)))
      .build();
    return new UnassignedDepositChangeResult(created, null);
  }

  public static String keyOf(String transferId, String depositAddress) {
    return Sha256.hex(lengthPrefixed(transferId) + lengthPrefixed(depositAddress)).substring(0, KEY_LENGTH);
  }

  private static String lengthPrefixed(String value) {
    return value.length() + ":" + value;
  }

  public static String keyOfReference(String reference) {
    var end = reference.indexOf(':');
    return end < 0 ? reference : reference.substring(0, end);
  }

  public String key() {
    return keyOf(transferId, depositAddress);
  }

  public String depositPostingReference() {
    return numbered(key() + ":" + Status.DEPOSIT_POSTING_TRIGGERED, RetriedPosting.DEPOSIT, null);
  }

  public String returnReference() {
    return key() + ":" + Status.RETURN_TRIGGERED + ":" + requireReturn().attempt();
  }

  public String returnPostingReference() {
    var attempt = requireReturn().attempt();
    return numbered(key() + ":" + Status.RETURN_POSTING_TRIGGERED + ":" + attempt, RetriedPosting.RETURN, attempt);
  }

  private String numbered(String firstReference, RetriedPosting posting, @Nullable Integer returnAttempt) {
    var retries = postingRetries.stream().filter(retry -> retry.retries(posting, returnAttempt)).count();
    return retries == 0 ? firstReference : firstReference + ":" + (retries + 1);
  }

  public String dropPostingReference() {
    return numbered(key() + ":" + DEPOSIT_DROPPED_SEGMENT, RetriedPosting.DROP, null);
  }

  public String returnFeePostingReference() {
    var attempt = requireReturn().attempt();
    return numbered(key() + ":" + Status.RETURN_FEE_POSTING_TRIGGERED + ":" + attempt, RetriedPosting.FEE, attempt);
  }

  public Optional<String> awaitedReference() {
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_TRIGGERED -> Optional.of(depositPostingReference());
      case DROP_POSTING_TRIGGERED -> Optional.of(dropPostingReference());
      case RETURN_FEE_POSTING_TRIGGERED -> Optional.of(returnFeePostingReference());
      case RETURN_TRIGGERED -> Optional.of(returnReference());
      case RETURN_POSTING_TRIGGERED -> Optional.of(returnPostingReference());
      default -> Optional.empty();
    };
  }

  public boolean hasItsConfirmations() {
    return confirmations >= requiredConfirmations;
  }

  public Optional<RecordWriteOff> dropLoss() {
    if (!reportedDropped() || !RETURN_WENT_OUT.contains(getCurrentState())) {
      return Optional.empty();
    }
    return Optional.of(new RecordWriteOff(key() + ":" + DROPPED_ORIGIN, null, depositAddress, amount,
      LedgerAccount.CUSTODY, DROPPED_AFTER_RETURN));
  }

  public boolean isReturnable() {
    return !reportedDropped() && POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(getCurrentState());
  }

  public boolean isReplayOf(ReturnOrder order) {
    var applied = returnOrders.stream()
      .filter(earlier -> earlier.idempotencyKey().equals(order.idempotencyKey()))
      .findFirst();
    if (applied.isEmpty()) {
      return false;
    }
    if (!applied.get().destinationAddress().equals(order.destinationAddress())
      || !applied.get().reason().equals(order.reason())) {
      throw IdempotencyException.returnKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public boolean isReplayOf(PostingRetryOrder order) {
    var applied = postingRetries.stream()
      .filter(earlier -> earlier.idempotencyKey().equals(order.idempotencyKey()))
      .findFirst();
    if (applied.isEmpty()) {
      return false;
    }
    if (!applied.get().reason().equals(order.reason())) {
      throw IdempotencyException.postingRetryKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public UnassignedDepositChangeResult postingRetried(PostingRetryOrder order, Clock clock) {
    var retry = switch (getCurrentState()) {
      case DEPOSIT_POSTING_FAILED -> PostingRetry.of(order, RetriedPosting.DEPOSIT, null);
      case RETURN_POSTING_FAILED -> PostingRetry.of(order, RetriedPosting.RETURN, requireReturn().attempt());
      case DROP_POSTING_FAILED -> PostingRetry.of(order, RetriedPosting.DROP, null);
      case RETURN_FEE_POSTING_FAILED -> PostingRetry.of(order, RetriedPosting.FEE, requireReturn().attempt());
      default -> throw PostingRetryNotOfferedException.of(this);
    };
    var retries = new ArrayList<>(postingRetries);
    retries.add(retry);
    var next = switch (retry.posting()) {
      case DEPOSIT -> Status.DEPOSIT_POSTING_TRIGGERED;
      case RETURN -> Status.RETURN_POSTING_TRIGGERED;
      case DROP -> Status.DROP_POSTING_TRIGGERED;
      case FEE -> Status.RETURN_FEE_POSTING_TRIGGERED;
    };
    return toBuilder().postingRetries(retries).build().changeState(next, order.operator(), order.reason(), clock);
  }

  public List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> depositSteps(SeenDeposit seen,
    Clock clock) {
    var steps = new ArrayList<Function<UnassignedDeposit, UnassignedDepositChangeResult>>();
    if (!stillConfirming()) {
      return List.of();
    }
    if (seen.confirmations() > confirmations) {
      steps.add(deposit -> deposit.confirmationsRose(seen.confirmations()));
    }
    var reachesItsConfirmations = Math.max(seen.confirmations(), confirmations) >= requiredConfirmations;
    if (reachesItsConfirmations) {
      steps.add(deposit -> deposit.confirmed(clock));
      steps.add(deposit -> deposit.depositPostingTriggered(clock));
    }
    return List.copyOf(steps);
  }

  public UnassignedDepositChangeResult confirmationsRose(int reported) {
    if (!stillConfirming() || reported <= confirmations) {
      throw new IllegalStateException("Confirmations of unassigned deposit %s cannot move from %d to %d in %s"
        .formatted(publicId, confirmations, reported, getCurrentState()));
    }
    return new UnassignedDepositChangeResult(toBuilder().confirmations(reported).build(), null);
  }

  public UnassignedDepositChangeResult confirmed(Clock clock) {
    return changeState(Status.CONFIRMED, UserDetails.SYSTEM_USER, null, clock);
  }

  public UnassignedDepositChangeResult dropped(Clock clock) {
    return toBuilder().droppedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build().changeState(Status.DROPPED,
      UserDetails.SYSTEM_USER, DROPPED_REASON, clock);
  }

  public List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> dropSteps(Clock clock) {
    var status = getCurrentState();
    if (status == Status.DROPPED || reportedDropped()) {
      return List.of();
    }
    if (status == Status.CONFIRMING) {
      return List.of(deposit -> deposit.dropped(clock));
    }
    if (POSTED_WITH_NO_RETURN_IN_FLIGHT.contains(status)) {
      return List.of(deposit -> deposit.droppedAfterConfirmations(clock),
        deposit -> deposit.dropPostingTriggered(clock));
    }
    return List.of(deposit -> deposit.droppedAfterConfirmations(clock));
  }

  public List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> postedSteps(PostingOutcome outcome,
    Clock clock) {
    if (outcome == PostingOutcome.POSTED && reportedDropped()) {
      switch (getCurrentState()) {
        case DEPOSIT_POSTING_TRIGGERED -> {
          return List.of(deposit -> deposit.depositPosted(outcome, clock),
            deposit -> deposit.dropPostingTriggered(clock));
        }
        case RETURN_FEE_POSTING_TRIGGERED -> {
          return List.of(deposit -> deposit.returnFeePosted(outcome, clock),
            deposit -> deposit.dropPostingTriggered(clock));
        }
        default -> {
        }
      }
    }
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_TRIGGERED -> List.of(deposit -> deposit.depositPosted(outcome, clock));
      case RETURN_POSTING_TRIGGERED -> List.of(deposit -> deposit.returnPosted(outcome, clock));
      case DROP_POSTING_TRIGGERED -> List.of(deposit -> deposit.dropPosted(outcome, clock));
      case RETURN_FEE_POSTING_TRIGGERED -> List.of(deposit -> deposit.returnFeePosted(outcome, clock));
      default -> List.of();
    };
  }

  public UnassignedDepositChangeResult dropPostingTriggered(Clock clock) {
    return changeState(Status.DROP_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, DROPPED_REASON, clock);
  }

  public UnassignedDepositChangeResult dropPosted(PostingOutcome outcome, Clock clock) {
    return outcome == PostingOutcome.POSTED
      ? changeState(Status.DROP_POSTING_COMPLETED, UserDetails.SYSTEM_USER, null, clock)
      : changeState(Status.DROP_POSTING_FAILED, UserDetails.SYSTEM_USER, "ledger-service refused the Posting",
        clock);
  }

  public UnassignedDepositChangeResult droppedAfterConfirmations(Clock clock) {
    if (stillConfirming() || reportedDropped()) {
      throw new IllegalStateException("Unassigned deposit %s cannot be dropped after its confirmations in %s"
        .formatted(publicId, getCurrentState()));
    }
    return new UnassignedDepositChangeResult(
      toBuilder().droppedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build(), null);
  }

  public UnassignedDepositChangeResult depositPostingTriggered(Clock clock) {
    return changeState(Status.DEPOSIT_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock);
  }

  public UnassignedDepositChangeResult depositPosted(PostingOutcome outcome, Clock clock) {
    return outcome == PostingOutcome.POSTED
      ? changeState(Status.DEPOSIT_POSTING_COMPLETED, UserDetails.SYSTEM_USER, null, clock)
      : changeState(Status.DEPOSIT_POSTING_FAILED, UserDetails.SYSTEM_USER, "ledger-service refused the Posting",
        clock);
  }

  public UnassignedDepositChangeResult returnRequested(ReturnOrder order, @Nullable CryptoAmount feeEstimate,
    Clock clock) {
    if (!isReturnable()) {
      throw DepositNotReturnableException.of(this);
    }
    var withheld = withheldFor(feeEstimate);
    var sent = new CryptoAmount(amount.value().subtract(withheld.value()), amount.asset());
    var attempt = depositReturn == null ? 1 : depositReturn.attempt() + 1;
    var asked = new DepositReturn(attempt, order.idempotencyKey(), order.destinationAddress(), order.reason(),
      order.operator().name(), sent, withheld, null, null, null);
    var orders = new ArrayList<>(returnOrders);
    orders.add(order);
    return toBuilder().depositReturn(asked).returnOrders(orders).build()
      .changeState(Status.RETURN_TRIGGERED, order.operator(), order.reason(), clock);
  }

  public UnassignedDepositChangeResult returnCompleted(String hash, @Nullable CryptoAmount fee, Clock clock) {
    return toBuilder().depositReturn(requireReturn().completed(hash, fee)).build()
      .changeState(Status.RETURN_COMPLETED, UserDetails.SYSTEM_USER, null, clock);
  }

  public UnassignedDepositChangeResult returnFailed(@Nullable String hash, String reason,
    @Nullable CryptoAmount fee, Clock clock) {
    return toBuilder().depositReturn(requireReturn().failed(hash, reason, fee)).build()
      .changeState(Status.RETURN_FAILED, UserDetails.SYSTEM_USER, reason, clock);
  }

  public List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> returnFailedSteps(@Nullable String hash,
    String reason, @Nullable CryptoAmount fee, Clock clock) {
    if (fee == null || fee.value().signum() <= 0) {
      return reportedDropped()
        ? List.of(deposit -> deposit.returnFailed(hash, reason, fee, clock),
          deposit -> deposit.dropPostingTriggered(clock))
        : List.of(deposit -> deposit.returnFailed(hash, reason, fee, clock));
    }
    return List.of(deposit -> deposit.returnFailed(hash, reason, fee, clock),
      deposit -> deposit.returnFeePostingTriggered(clock));
  }

  public UnassignedDepositChangeResult returnFeePostingTriggered(Clock clock) {
    return changeState(Status.RETURN_FEE_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock);
  }

  public UnassignedDepositChangeResult returnFeePosted(PostingOutcome outcome, Clock clock) {
    return outcome == PostingOutcome.POSTED
      ? changeState(Status.RETURN_FEE_POSTING_COMPLETED, UserDetails.SYSTEM_USER, null, clock)
      : changeState(Status.RETURN_FEE_POSTING_FAILED, UserDetails.SYSTEM_USER, "ledger-service refused the Posting",
        clock);
  }

  public UnassignedDepositChangeResult returnPostingTriggered(Clock clock) {
    return changeState(Status.RETURN_POSTING_TRIGGERED, UserDetails.SYSTEM_USER, null, clock);
  }

  public UnassignedDepositChangeResult returnPosted(PostingOutcome outcome, Clock clock) {
    return outcome == PostingOutcome.POSTED
      ? changeState(Status.RETURN_POSTING_COMPLETED, UserDetails.SYSTEM_USER, null, clock)
      : changeState(Status.RETURN_POSTING_FAILED, UserDetails.SYSTEM_USER, "ledger-service refused the Posting",
        clock);
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private boolean stillConfirming() {
    return getCurrentState() == Status.CONFIRMING;
  }

  private boolean reportedDropped() {
    return droppedAt != null;
  }

  private CryptoAmount withheldFor(@Nullable CryptoAmount feeEstimate) {
    if (!paysItsOwnFee(amount.asset())) {
      return new CryptoAmount(java.math.BigDecimal.ZERO, amount.asset());
    }
    var fee = Objects.requireNonNull(feeEstimate, "A BTC or ETH return needs a fee estimate");
    if (fee.asset() != amount.asset()) {
      throw new IllegalArgumentException("A %s return's fee is in %s, got %s".formatted(amount.asset(),
        amount.asset(), fee));
    }
    if (!amount.isGreaterThan(fee)) {
      throw DepositBelowNetworkFeeException.of(publicId, amount, fee);
    }
    return fee;
  }

  public static boolean paysItsOwnFee(Asset asset) {
    return asset.paysItsOwnNetworkFee();
  }

  private DepositReturn requireReturn() {
    return Objects.requireNonNull(depositReturn, "The unassigned deposit has no return");
  }

  private static UnassignedDepositPostingRequested depositPostingRequest(UnassignedDeposit deposit) {
    return new UnassignedDepositPostingRequested(deposit.publicId(), deposit.depositAddress(),
      deposit.depositPostingReference(), DEPOSIT_RECEIVED, List.of(
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, deposit.amount()),
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.CREDIT, deposit.amount())));
  }

  private static UnassignedDepositPostingRequested dropPostingRequest(UnassignedDeposit deposit) {
    return new UnassignedDepositPostingRequested(deposit.publicId(), deposit.depositAddress(),
      deposit.dropPostingReference(), DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, deposit.amount()),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, deposit.amount())));
  }

  private static UnassignedDepositPostingRequested returnFeePostingRequest(UnassignedDeposit deposit) {
    var fee = Objects.requireNonNull(deposit.requireReturn().networkFee(), "A fee Posting needs the fee paid");
    return new UnassignedDepositPostingRequested(deposit.publicId(), deposit.depositAddress(),
      deposit.returnFeePostingReference(), DEPOSIT_RETURN_FAILED, List.of(
        new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, fee)));
  }

  private static UnassignedDepositReturnRequested returnRequest(UnassignedDeposit deposit) {
    var asked = deposit.requireReturn();
    return new UnassignedDepositReturnRequested(deposit.publicId(), deposit.depositAddress(), deposit.transferId(),
      deposit.returnReference(), asked.destinationAddress(), asked.amount());
  }

  private static UnassignedDepositPostingRequested returnPostingRequest(UnassignedDeposit deposit) {
    var returned = deposit.requireReturn();
    var entries = new ArrayList<PostingEntry>();
    entries.add(new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, deposit.amount()));
    entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, returned.amount()));
    if (returned.withheld().value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, returned.withheld()));
    }
    var fee = returned.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      entries.add(new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, fee));
      entries.add(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, fee));
    }
    return new UnassignedDepositPostingRequested(deposit.publicId(), deposit.depositAddress(),
      deposit.returnPostingReference(), DEPOSIT_RETURNED, entries);
  }

  private UnassignedDepositChangeResult changeState(Status next, UserDetails by, @Nullable String reason,
    Clock clock) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, by, reason, clock));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new UnassignedDepositChangeResult(changed, action.apply(changed));
  }
}
