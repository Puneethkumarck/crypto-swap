package com.cryptoswap.venue.domain.depositwatch.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.DepositWatchChangeResult;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import com.cryptoswap.venue.domain.exceptions.DepositWatchStateMachineException;
import com.cryptoswap.venue.domain.exceptions.UnusableCreditException;
import com.cryptoswap.venue.domain.statemachine.StateMachine;
import com.cryptoswap.venue.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One swept deposit that exchange-service asked about, until the Venue credits it (ADR-0002). The
// idempotent reference names the request that opened it. WATCHING until the Venue credits the
// deposit, which publishes DepositCredited; FAILED, publishing nothing, only after maxFailedChecks
// failures specific to the watch. A watch has no deadline (ADR-0021).
@Builder(toBuilder = true, access = PACKAGE)
public record DepositWatch(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  Instant requestedAt,
  @Nullable CryptoAmount creditedAmount,
  @Nullable Instant creditedAt,
  int failedChecks,
  List<StatusHistory> statusHistory) implements StateProvider<DepositWatch.Status> {

  public enum Status {

    WATCHING, CREDITED, FAILED;

    // The status shown outside venue-service; derived, never stored.
    public ExternalStatus external() {
      return switch (this) {
        case WATCHING -> ExternalStatus.PROCESSING;
        case CREDITED -> ExternalStatus.COMPLETED;
        case FAILED -> ExternalStatus.FAILED;
      };
    }
  }

  public enum ExternalStatus {

    PROCESSING(false), COMPLETED(true), FAILED(true);

    private final boolean finalState;

    ExternalStatus(boolean finalState) {
      this.finalState = finalState;
    }

    // Whether the watch can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  static final StateMachine<Status, DepositWatch> STATE_MACHINE = StateMachine.<Status, DepositWatch>builder()
    .withExceptionProvider(DepositWatchStateMachineException::new)
    .withTransition(Status.WATCHING, Status.CREDITED, DepositCredited::of)
    .withTransition(Status.WATCHING, Status.FAILED, StateMachine.noAction())
    .build();

  public DepositWatch {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(requestedAt, "requestedAt");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A deposit watch has at least one status");
    }
  }

  // Ids are time-ordered, so the order of internal ids is the order watches were opened in.
  public static DepositWatch createNew(WatchDeposit request, Clock clock) {
    return DepositWatch.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .exchangeId(request.exchangeId())
      .idempotencyReference(request.idempotencyReference())
      .asset(request.asset())
      .transactionHash(request.transactionHash())
      .requestedAt(clock.instant())
      .failedChecks(0)
      .statusHistory(List.of(StatusHistory.newStatus(Status.WATCHING, clock)))
      .build();
  }

  // Whether the request asks about the same deposit for the same Exchange. Transaction hashes are
  // hexadecimal, so letter case does not tell two apart.
  public boolean watches(WatchDeposit request) {
    return exchangeId.equals(request.exchangeId()) && asset == request.asset()
      && transactionHash.equalsIgnoreCase(request.transactionHash());
  }

  public boolean isWatching() {
    return getCurrentState() == Status.WATCHING;
  }

  // Closes the watch with the amount the Venue reports, which must be a positive amount of the
  // watch's Asset; any other figure throws UnusableCreditException.
  public DepositWatchChangeResult credit(BigDecimal reported, Clock clock) {
    STATE_MACHINE.getTransitionAction(this, Status.CREDITED);
    if (reported.signum() <= 0 || reported.stripTrailingZeros().scale() > asset.decimals()) {
      throw UnusableCreditException.of(publicId, reported, asset);
    }
    return toBuilder().creditedAmount(new CryptoAmount(reported, asset)).creditedAt(clock.instant()).build()
      .changeState(Status.CREDITED, clock, null);
  }

  // Counts a failure specific to this watch. Below the limit only the count changes; at the limit
  // the watch is FAILED with the reason.
  public DepositWatchChangeResult recordFailedCheck(int maxFailedChecks, String reason, Clock clock) {
    STATE_MACHINE.getTransitionAction(this, Status.FAILED);
    var counted = toBuilder().failedChecks(failedChecks + 1).build();
    if (counted.failedChecks() < maxFailedChecks) {
      return new DepositWatchChangeResult(counted, null);
    }
    return counted.changeState(Status.FAILED, clock, reason);
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private DepositWatchChangeResult changeState(Status next, Clock clock, @Nullable String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new DepositWatchChangeResult(changed, action.apply(changed));
  }
}
