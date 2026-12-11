package com.cryptoswap.custody.domain.deposit.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.StoredTime;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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
  @Nullable Integer requiredConfirmations,
  Instant firstSeenAt,
  Instant updatedAt,
  List<StatusHistory> statusHistory) implements StateProvider<Deposit.Status> {

  public enum Status {

    SEEN, DROPPED;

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

    public boolean isFinalState() {
      return finalState;
    }
  }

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

  public static DepositChangeResult createNew(IncomingTransfer transfer, Credit credit, @Nullable UUID exchangeId,
    int requiredConfirmations, Clock clock) {
    var now = StoredTime.now(clock);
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
      .requiredConfirmations(requiredConfirmations)
      .firstSeenAt(now)
      .updatedAt(now)
      .statusHistory(List.of(StatusHistory.newStatus(Status.SEEN, clock, null)))
      .build();
    return new DepositChangeResult(deposit, deposit.notified());
  }

  public Optional<DepositChangeResult> confirmedFurther(IncomingTransfer transfer, Credit credit, Clock clock) {
    if (isDropped() || !reportsMoreConfirmations(transfer)) {
      return Optional.empty();
    }
    var changed = toBuilder()
      .amount(credit.amount())
      .transactionHash(transfer.transactionHash())
      .confirmations(transfer.confirmations())
      .updatedAt(StoredTime.now(clock))
      .build();
    return Optional.of(new DepositChangeResult(changed, changed.notified()));
  }

  private boolean reportsMoreConfirmations(IncomingTransfer transfer) {
    return transfer.confirmations() > confirmations;
  }

  public DepositChangeResult drop(IncomingTransfer dropped, Clock clock) {
    var changed = toBuilder().updatedAt(StoredTime.now(clock)).build();
    return changed.changeState(Status.DROPPED, clock, dropped.dropReason());
  }

  public int requiredConfirmationsOr(int configuredNow) {
    return requiredConfirmations == null ? configuredNow : requiredConfirmations;
  }

  public boolean isDropped() {
    return getCurrentState() == Status.DROPPED;
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  public DepositNotified notified() {
    return new DepositNotified(publicId, exchangeId, address, transferId, transactionHash, confirmations, amount,
      firstSeenAt);
  }

  private DepositChangeResult changeState(Status next, Clock clock, String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new DepositChangeResult(changed, action.apply(changed));
  }
}
