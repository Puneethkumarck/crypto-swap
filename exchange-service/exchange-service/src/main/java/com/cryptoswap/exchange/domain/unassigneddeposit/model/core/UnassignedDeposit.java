package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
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

// A deposit custody-service saw at a Deposit Address no Exchange held (#44), kept so that it is recorded in the
// Ledger and an operator can return it to its sender. One per vendor transfer ID and Deposit Address: one transfer
// can credit two of our addresses. Its lifecycle is a state machine with no timers (ADR-0011): it gains
// confirmations, is recorded in the Ledger once its Asset's confirmations are reached, and is returned when an
// operator asks, again after a failed return. Every request it publishes is keyed by its Deposit Address
// (ADR-0014) and named by a reference derived from its key, which is derived from the transfer ID and the address.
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
  List<StatusHistory> statusHistory) implements StateProvider<UnassignedDeposit.Status> {

  public static final int KEY_LENGTH = 40;
  public static final String DEPOSIT_RECEIVED = "Unassigned deposit received";
  public static final String DEPOSIT_RETURNED = "Unassigned deposit returned";

  public enum Status {
    CONFIRMING, CONFIRMED, DROPPED, DEPOSIT_POSTING_TRIGGERED, DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED, RETURN_TRIGGERED, RETURN_COMPLETED, RETURN_FAILED, RETURN_POSTING_TRIGGERED, RETURN_POSTING_COMPLETED, RETURN_POSTING_FAILED
  }

  // The statuses an operator may return a deposit from: its Posting is recorded, and no return holds it.
  private static final Set<Status> RETURNABLE = EnumSet.of(Status.DEPOSIT_POSTING_COMPLETED, Status.RETURN_FAILED);

  // @formatter:off
  static final StateMachine<Status, UnassignedDeposit> STATE_MACHINE = StateMachine.<Status, UnassignedDeposit>builder()
    .withExceptionProvider(UnassignedDepositStateMachineException::new)
    .withTransitionsFrom(Status.CONFIRMING, Set.of(Status.CONFIRMED, Status.DROPPED), StateMachine.noAction())
    .withTransition(Status.CONFIRMED, Status.DEPOSIT_POSTING_TRIGGERED, UnassignedDeposit::depositPostingRequest)
    .withTransitionsFrom(Status.DEPOSIT_POSTING_TRIGGERED,
      Set.of(Status.DEPOSIT_POSTING_COMPLETED, Status.DEPOSIT_POSTING_FAILED), StateMachine.noAction())
    .withTransition(Status.DEPOSIT_POSTING_COMPLETED, Status.RETURN_TRIGGERED, UnassignedDeposit::returnRequest)
    .withTransition(Status.RETURN_FAILED, Status.RETURN_TRIGGERED, UnassignedDeposit::returnRequest)
    .withTransitionsFrom(Status.RETURN_TRIGGERED, Set.of(Status.RETURN_COMPLETED, Status.RETURN_FAILED),
      StateMachine.noAction())
    .withTransition(Status.RETURN_COMPLETED, Status.RETURN_POSTING_TRIGGERED, UnassignedDeposit::returnPostingRequest)
    .withTransitionsFrom(Status.RETURN_POSTING_TRIGGERED,
      Set.of(Status.RETURN_POSTING_COMPLETED, Status.RETURN_POSTING_FAILED), StateMachine.noAction())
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
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("An unassigned deposit has at least one status");
    }
    if (depositAddress.isBlank()) {
      throw new IllegalArgumentException("An unassigned deposit has a Deposit Address");
    }
  }

  // A deposit first seen at an address no Exchange held, with the confirmations its Asset needs now.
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
      .statusHistory(List.of(StatusHistory.newStatus(Status.CONFIRMING, UserDetails.SYSTEM_USER, null, clock)))
      .build();
    return new UnassignedDepositChangeResult(created, null);
  }

  // The first 40 hexadecimal characters of SHA-256 over the transfer ID and the Deposit Address, each written with
  // its length first, so no transfer ID can pass for part of an address.
  public static String keyOf(String transferId, String depositAddress) {
    return Sha256.hex(transferId.length() + ":" + transferId + depositAddress.length() + ":" + depositAddress)
      .substring(0, KEY_LENGTH);
  }

  // The key a reference starts with, before its first ':'.
  public static String keyOfReference(String reference) {
    var end = reference.indexOf(':');
    return end < 0 ? reference : reference.substring(0, end);
  }

  public String key() {
    return keyOf(transferId, depositAddress);
  }

  public String depositPostingReference() {
    return key() + ":" + Status.DEPOSIT_POSTING_TRIGGERED;
  }

  // The reference of the latest return, under which custody-service sends it once: at most 64 characters.
  public String returnReference() {
    return key() + ":" + Status.RETURN_TRIGGERED + ":" + requireReturn().attempt();
  }

  public String returnPostingReference() {
    return key() + ":" + Status.RETURN_POSTING_TRIGGERED + ":" + requireReturn().attempt();
  }

  // The reference of the request whose result the deposit waits on, if it waits on one.
  public Optional<String> awaitedReference() {
    return switch (getCurrentState()) {
      case DEPOSIT_POSTING_TRIGGERED -> Optional.of(depositPostingReference());
      case RETURN_TRIGGERED -> Optional.of(returnReference());
      case RETURN_POSTING_TRIGGERED -> Optional.of(returnPostingReference());
      default -> Optional.empty();
    };
  }

  public boolean hasItsConfirmations() {
    return confirmations >= requiredConfirmations;
  }

  // A deposit custody-service reported dropped is never returned, whatever its status: its coins may not be ours.
  public boolean isReturnable() {
    return droppedAt == null && RETURNABLE.contains(getCurrentState());
  }

  // Whether the operator's order was already applied, by this or an earlier return; the same key with another
  // address or reason is refused, as a key never means two requests (Architecture standard, Idempotency keys).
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

  // The steps a report of the deposit takes it through, for the UnassignedDepositStateUpdater: while it confirms,
  // its confirmations rise to the report's, and once they reach its Asset's count it is confirmed and its Posting is
  // requested. None once it is confirmed or dropped, so a redelivery or a later report changes nothing.
  public List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> depositSteps(SeenDeposit seen,
    Clock clock) {
    var steps = new ArrayList<Function<UnassignedDeposit, UnassignedDepositChangeResult>>();
    if (getCurrentState() != Status.CONFIRMING) {
      return List.of();
    }
    if (seen.confirmations() > confirmations) {
      steps.add(deposit -> deposit.confirmationsRose(seen.confirmations()));
    }
    if (Math.max(seen.confirmations(), confirmations) >= requiredConfirmations) {
      steps.add(deposit -> deposit.confirmed(clock));
      steps.add(deposit -> deposit.depositPostingTriggered(clock));
    }
    return List.copyOf(steps);
  }

  // A later report of a deposit still confirming: only its confirmations rise. Nothing is announced.
  public UnassignedDepositChangeResult confirmationsRose(int reported) {
    if (getCurrentState() != Status.CONFIRMING || reported <= confirmations) {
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
      UserDetails.SYSTEM_USER, "The custody vendor reports the transfer dropped",
      clock);
  }

  // A drop once the deposit has its confirmations: its status and Ledger record stay for an operator, but it can no
  // longer be returned. Nothing is announced.
  public UnassignedDepositChangeResult droppedAfterConfirmations(Clock clock) {
    if (getCurrentState() == Status.CONFIRMING || droppedAt != null) {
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

  // An operator's return. A BTC or ETH deposit is sent less the network fee estimated for its Asset, which must be
  // given and must be smaller than the deposit; a token is sent whole, its ETH fee ours, and takes no estimate.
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

  // BTC and ETH pay their network fee in their own Asset; USDT and USDC pay it in ETH.
  public static boolean paysItsOwnFee(Asset asset) {
    return asset == Asset.BTC || asset == Asset.ETH;
  }

  private DepositReturn requireReturn() {
    return Objects.requireNonNull(depositReturn, "The unassigned deposit has no return");
  }

  // The amount received is at custody (a debit) and owed to its unknown sender (a credit).
  private static UnassignedDepositPostingRequested depositPostingRequest(UnassignedDeposit deposit) {
    return new UnassignedDepositPostingRequested(deposit.publicId(), deposit.depositAddress(),
      deposit.depositPostingReference(), DEPOSIT_RECEIVED, List.of(
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, deposit.amount()),
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.CREDIT, deposit.amount())));
  }

  private static UnassignedDepositReturnRequested returnRequest(UnassignedDeposit deposit) {
    var asked = deposit.requireReturn();
    return new UnassignedDepositReturnRequested(deposit.publicId(), deposit.depositAddress(), deposit.transferId(),
      deposit.returnReference(), asked.destinationAddress(), asked.amount());
  }

  // Nothing is owed to the sender any more: the amount sent left custody, the amount withheld paid toward the fee,
  // and the fee the vendor reports left custody in its own Asset as a network fee we paid.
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
