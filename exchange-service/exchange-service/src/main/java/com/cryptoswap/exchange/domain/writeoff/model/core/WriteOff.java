package com.cryptoswap.exchange.domain.writeoff.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffActionNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffChangeResult;
import com.cryptoswap.exchange.domain.writeoff.model.events.ShortfallWriteOffSettled;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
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
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true, access = PACKAGE)
public record WriteOff(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  String origin,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  CryptoAmount amount,
  LedgerAccount creditedAccount,
  String reason,
  Instant createdAt,
  List<WriteOffOrder> orders,
  List<StatusHistory> statusHistory) implements StateProvider<WriteOff.Status> {

  public static final String POSTING_STEP = "WRITE_OFF_POSTING_TRIGGERED";
  private static final Pattern POSTING_REFERENCE = Pattern.compile(
    "^([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}):" + POSTING_STEP + "(:[1-9][0-9]*)?$");
  private static final String REFUSED_REASON = "ledger-service refused the Posting";
  private static final Pattern SHORTFALL_ORIGIN = Pattern.compile(
    "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}:VENUE_RETURN_SHORTFALL(:[1-9][0-9]*)?$");

  public enum Status {
    PENDING, POSTING_TRIGGERED, POSTING_COMPLETED, POSTING_FAILED, REJECTED
  }

  private static final Set<Status> SENT = EnumSet.of(Status.POSTING_TRIGGERED, Status.POSTING_COMPLETED,
    Status.POSTING_FAILED);

  // @formatter:off
  static final StateMachine<Status, WriteOff> STATE_MACHINE = StateMachine.<Status, WriteOff>builder()
    .withExceptionProvider(WriteOffStateMachineException::new)
    .withTransition(Status.PENDING, Status.POSTING_TRIGGERED, WriteOff::postingRequest)
    .withTransition(Status.PENDING, Status.REJECTED, writeOff -> writeOff.shortfallSettled(false))
    .withTransition(Status.POSTING_TRIGGERED, Status.POSTING_COMPLETED, writeOff -> writeOff.shortfallSettled(true))
    .withTransition(Status.POSTING_TRIGGERED, Status.POSTING_FAILED, StateMachine.noAction())
    .withTransition(Status.POSTING_FAILED, Status.POSTING_TRIGGERED, WriteOff::postingRequest)
    .build();
  // @formatter:on

  public WriteOff {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(creditedAccount, "creditedAccount");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(createdAt, "createdAt");
    orders = List.copyOf(Objects.requireNonNull(orders, "orders"));
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A write-off has at least one status");
    }
  }

  public static WriteOffChangeResult createNew(RecordWriteOff command, Clock clock) {
    var created = WriteOff.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getRandomBased())
      .version(null)
      .origin(command.origin())
      .exchangeId(command.exchangeId())
      .depositAddress(command.depositAddress())
      .amount(command.amount())
      .creditedAccount(command.creditedAccount())
      .reason(command.reason())
      .createdAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .orders(List.of())
      .statusHistory(List.of(StatusHistory.newStatus(Status.PENDING, UserDetails.SYSTEM_USER, command.reason(),
        clock)))
      .build();
    return new WriteOffChangeResult(created, null);
  }

  public static boolean isPostingReference(String reference) {
    return POSTING_REFERENCE.matcher(reference).matches();
  }

  public static UUID publicIdOfReference(String reference) {
    var matcher = POSTING_REFERENCE.matcher(reference);
    if (!matcher.matches()) {
      throw new IllegalArgumentException("Not a write-off's Posting reference: " + reference);
    }
    return UUID.fromString(matcher.group(1));
  }

  public List<PostingEntry> entries() {
    return entriesOf(amount, creditedAccount);
  }

  public static List<PostingEntry> entriesOf(CryptoAmount amount, LedgerAccount creditedAccount) {
    return List.of(new PostingEntry(LedgerAccount.LOSSES, EntrySide.DEBIT, amount),
      new PostingEntry(creditedAccount, EntrySide.CREDIT, amount));
  }

  public String postingReference() {
    return referenceOf(publicId, postingRetries());
  }

  public long postingRetries() {
    return orders.stream().filter(order -> order.action() == WriteOffAction.RETRY).count();
  }

  public static Optional<String> sentReferenceOf(UUID publicId, Status status, long postingRetries) {
    return SENT.contains(status) ? Optional.of(referenceOf(publicId, postingRetries)) : Optional.empty();
  }

  private static String referenceOf(UUID publicId, long postingRetries) {
    var first = publicId + ":" + POSTING_STEP;
    return postingRetries == 0 ? first : first + ":" + (postingRetries + 1);
  }

  public Optional<String> awaitedReference() {
    return getCurrentState() == Status.POSTING_TRIGGERED ? Optional.of(postingReference()) : Optional.empty();
  }

  public boolean hasSubject(@Nullable UUID otherExchangeId, @Nullable String otherDepositAddress) {
    return Objects.equals(exchangeId, otherExchangeId) && Objects.equals(depositAddress, otherDepositAddress);
  }

  public boolean isReplayOf(WriteOffOrder order) {
    var applied = orders.stream()
      .filter(earlier -> earlier.idempotencyKey().equalsIgnoreCase(order.idempotencyKey()))
      .findFirst();
    if (applied.isEmpty()) {
      return false;
    }
    if (!applied.get().asksTheSameAs(order)) {
      throw IdempotencyException.writeOffKeyReused(order.idempotencyKey());
    }
    return true;
  }

  public WriteOffChangeResult ordered(WriteOffOrder order, Clock clock) {
    var offeredFrom = order.action() == WriteOffAction.RETRY ? Status.POSTING_FAILED : Status.PENDING;
    if (getCurrentState() != offeredFrom) {
      throw WriteOffActionNotOfferedException.of(this, order.action());
    }
    var next = order.action() == WriteOffAction.REJECT ? Status.REJECTED : Status.POSTING_TRIGGERED;
    var kept = new ArrayList<>(orders);
    kept.add(order);
    return toBuilder().orders(kept).build().changeState(next, order.operator(), order.reason(), clock);
  }

  public WriteOffChangeResult posted(PostingOutcome outcome, Clock clock) {
    return outcome == PostingOutcome.POSTED
      ? changeState(Status.POSTING_COMPLETED, UserDetails.SYSTEM_USER, null, clock)
      : changeState(Status.POSTING_FAILED, UserDetails.SYSTEM_USER, REFUSED_REASON, clock);
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  public boolean settlesAShortfall() {
    return exchangeId != null && SHORTFALL_ORIGIN.matcher(origin).matches();
  }

  private @Nullable ShortfallWriteOffSettled shortfallSettled(boolean posted) {
    return settlesAShortfall()
      ? new ShortfallWriteOffSettled(publicId, Objects.requireNonNull(exchangeId), origin, posted)
      : null;
  }

  private static WriteOffPostingRequested postingRequest(WriteOff writeOff) {
    return new WriteOffPostingRequested(writeOff.publicId(), writeOff.exchangeId(), writeOff.depositAddress(),
      writeOff.postingReference(), writeOff.reason(), writeOff.entries());
  }

  private WriteOffChangeResult changeState(Status next, UserDetails by, @Nullable String why, Clock clock) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, by, why, clock));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new WriteOffChangeResult(changed, action.apply(changed));
  }
}
