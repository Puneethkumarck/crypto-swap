package com.cryptoswap.custody.domain.deposit.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.DepositChangeResult;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.exceptions.DepositStateMachineException;
import com.cryptoswap.custody.domain.statemachine.StateMachine;
import com.cryptoswap.custody.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One vendor transfer's credit to one address of our wallet, with the confirmations its last
// deposit notification carried. The Exchange ID is the one that held the address when the
// deposit was first seen, null when none did, and never changes. SEEN while the vendor reports
// the transfer live, its confirmations only rising; DROPPED once the vendor reports it removed,
// failed or replaced, which is final (#76). The publicId stays in custody-service: notifications
// name the vendor's transfer ID. Its instants are kept to the microsecond, as the database stores
// them, so an event carries the same instants whether it was made before or after the deposit
// was read back.
@Builder(toBuilder = true, access = PACKAGE)
public record Deposit(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  String transferId,
  String address,
  @Nullable UUID exchangeId,
  CryptoAmount amount,
  String transactionHash,
  int confirmations,
  Instant firstSeenAt,
  Instant updatedAt,
  List<StatusHistory> statusHistory) implements StateProvider<Deposit.Status> {

  public enum Status {

    SEEN, DROPPED;

    // The status shown outside the aggregate; derived, never stored.
    public ExternalStatus external() {
      return switch (this) {
        case SEEN -> ExternalStatus.LIVE;
        case DROPPED -> ExternalStatus.DROPPED;
      };
    }
  }

  public enum ExternalStatus {

    LIVE(false), DROPPED(true);

    private final boolean finalState;

    ExternalStatus(boolean finalState) {
      this.finalState = finalState;
    }

    // Whether the deposit can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  // A drop publishes the deposit-dropped notification; nothing else changes the status.
  static final StateMachine<Status, Deposit> STATE_MACHINE = StateMachine.<Status, Deposit>builder()
    .withExceptionProvider(DepositStateMachineException::new)
    .withTransition(Status.SEEN, Status.DROPPED, DepositDropped::of)
    .build();

  public Deposit {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(firstSeenAt, "firstSeenAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A deposit has at least one status");
    }
  }

  // A deposit seen for the first time, announced with the confirmations the vendor reports.
  public static DepositChangeResult createNew(IncomingTransfer transfer, Credit credit, @Nullable UUID exchangeId,
    Clock clock) {
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var deposit = Deposit.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .transferId(transfer.transferId())
      .address(credit.address())
      .exchangeId(exchangeId)
      .amount(credit.amount())
      .transactionHash(transfer.transactionHash())
      .confirmations(transfer.confirmations())
      .firstSeenAt(now)
      .updatedAt(now)
      .statusHistory(List.of(StatusHistory.newStatus(Status.SEEN, clock)))
      .build();
    return new DepositChangeResult(deposit, deposit.notified());
  }

  // The deposit as the vendor now reports it, announced, when it has gained confirmations since the
  // last notification; empty when it has not, so a replay or a late, older report changes nothing,
  // and empty for a dropped deposit, which stays dropped.
  public Optional<DepositChangeResult> confirmedFurther(IncomingTransfer transfer, Credit credit, Clock clock) {
    if (isDropped() || transfer.confirmations() <= confirmations) {
      return Optional.empty();
    }
    var changed = toBuilder()
      .amount(credit.amount())
      .transactionHash(transfer.transactionHash())
      .confirmations(transfer.confirmations())
      .updatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .build();
    return Optional.of(new DepositChangeResult(changed, changed.notified()));
  }

  // The vendor reports the transfer removed, failed or replaced: the deposit is dropped and that is
  // announced.
  public DepositChangeResult drop(Clock clock) {
    var changed = toBuilder().updatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build();
    return changed.changeState(Status.DROPPED, clock);
  }

  public boolean isDropped() {
    return getCurrentState() == Status.DROPPED;
  }

  // The Kafka key of its notifications: the Exchange ID, or the address when no Exchange held it
  // (ADR-0014).
  public String key() {
    return exchangeId != null ? exchangeId.toString() : address;
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  // The deposit notification of the deposit as it stands.
  public DepositNotified notified() {
    return new DepositNotified(publicId, exchangeId, address, transferId, transactionHash, confirmations, amount,
      firstSeenAt);
  }

  private DepositChangeResult changeState(Status next, Clock clock) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new DepositChangeResult(changed, action.apply(changed));
  }
}
