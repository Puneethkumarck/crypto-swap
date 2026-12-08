package com.cryptoswap.venue.domain.venueorder.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRuleViolationException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderStateMachineException;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.statemachine.StateMachine;
import com.cryptoswap.venue.domain.statemachine.StateProvider;
import com.cryptoswap.venue.domain.venueorder.model.VenueOrderChangeResult;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true, access = PACKAGE)
public record VenueOrder(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  UUID exchangeId,
  String idempotencyReference,
  CryptoAmount amount,
  Asset receiveAsset,
  Instant requestedAt,
  @Nullable Instant claimedUntil,
  @Nullable Instant placementAttemptedAt,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmount sold,
  @Nullable CryptoAmount proceeds,
  @Nullable CryptoAmount venueFee,
  @Nullable CryptoAmount tradableRemainder,
  @Nullable String failureReason,
  @Nullable Instant settledAt,
  List<StatusHistory> statusHistory) implements StateProvider<VenueOrder.Status> {

  public enum Status {

    PLACE_TRIGGERED, PLACE_COMPLETED, PLACE_FAILED;

    public ExternalStatus external() {
      return switch (this) {
        case PLACE_TRIGGERED -> ExternalStatus.PROCESSING;
        case PLACE_COMPLETED -> ExternalStatus.COMPLETED;
        case PLACE_FAILED -> ExternalStatus.FAILED;
      };
    }
  }

  public enum ExternalStatus {

    PROCESSING(false), COMPLETED(true), FAILED(true);

    private final boolean finalState;

    ExternalStatus(boolean finalState) {
      this.finalState = finalState;
    }

    public boolean isFinalState() {
      return finalState;
    }
  }

  public static final int MAX_REASON_LENGTH = 255;
  private static final String CUT = "...";

  static final StateMachine<Status, VenueOrder> STATE_MACHINE = StateMachine.<Status, VenueOrder>builder()
    .withExceptionProvider(VenueOrderStateMachineException::new)
    .withTransition(Status.PLACE_TRIGGERED, Status.PLACE_COMPLETED, VenueOrderSettled::of)
    .withTransition(Status.PLACE_TRIGGERED, Status.PLACE_FAILED, VenueOrderSettled::of)
    .build();

  public VenueOrder {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(receiveAsset, "receiveAsset");
    Objects.requireNonNull(requestedAt, "requestedAt");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A Venue Order has at least one status");
    }
  }

  public static VenueOrder createNew(PlaceVenueOrder request, Clock clock, Duration claim) {
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return VenueOrder.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .exchangeId(request.exchangeId())
      .idempotencyReference(request.idempotencyReference())
      .amount(request.amount())
      .receiveAsset(request.receiveAsset())
      .requestedAt(now)
      .claimedUntil(now.plus(claim))
      .statusHistory(List.of(StatusHistory.newStatus(Status.PLACE_TRIGGERED, clock, null)))
      .build();
  }

  public Asset sendAsset() {
    return amount.asset();
  }

  public Pair pair() {
    return new Pair(sendAsset(), receiveAsset);
  }

  public MarketOrder order() {
    return new MarketOrder(publicId.toString(), pair(), amount);
  }

  public boolean matches(PlaceVenueOrder request) {
    return exchangeId.equals(request.exchangeId()) && sendAsset() == request.amount().asset()
      && amount.value().compareTo(request.amount().value()) == 0 && receiveAsset == request.receiveAsset();
  }

  public boolean isInFlight() {
    return getCurrentState() == Status.PLACE_TRIGGERED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  public boolean placementAttempted() {
    return placementAttemptedAt != null;
  }

  public @Nullable CryptoAmount unfilled() {
    return sold == null ? null : CryptoAmount.difference(amount, sold);
  }

  public @Nullable BigDecimal price() {
    if (sold == null || proceeds == null || !sold.isPositive()) {
      return null;
    }
    return proceeds.value().divide(sold.value(), MathContext.DECIMAL64).stripTrailingZeros();
  }

  public VenueOrderChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  public VenueOrderChangeResult unclaim() {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  public VenueOrderChangeResult recordPlacementAttempt(Clock clock, Duration claim) {
    refuseUnlessInFlight();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var firstAttemptAt = placementAttemptedAt != null ? placementAttemptedAt : now;
    return withoutEvent(toBuilder()
      .placementAttemptedAt(firstAttemptAt)
      .claimedUntil(now.plus(claim))
      .build());
  }

  public VenueOrderChangeResult forgetPlacementAttempt() {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().placementAttemptedAt(null).build());
  }

  public VenueOrderChangeResult complete(VenueFill fill, Clock clock) {
    var soldAmount = CryptoAmount.roundedUp(fill.sold(), sendAsset());
    if (amount.isLessThan(soldAmount)) {
      throw new IllegalArgumentException("Venue Order %s sold %s, more than the %s asked".formatted(publicId,
        soldAmount.value().toPlainString(), amount.value().toPlainString()));
    }
    return toBuilder()
      .venueOrderReference(fill.venueOrderReference())
      .sold(soldAmount)
      .proceeds(CryptoAmount.roundedDown(fill.proceeds(), receiveAsset))
      .venueFee(CryptoAmount.roundedUp(fill.fee(), receiveAsset))
      .tradableRemainder(roundedDownTradableRemainderCappedAtUnsold(fill, soldAmount))
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(Status.PLACE_COMPLETED, clock, null);
  }

  private CryptoAmount roundedDownTradableRemainderCappedAtUnsold(VenueFill fill, CryptoAmount soldAmount) {
    var tradable = CryptoAmount.roundedDown(fill.tradableRemainder(), sendAsset());
    var unfilled = CryptoAmount.difference(amount, soldAmount);
    return unfilled.isLessThan(tradable) ? unfilled : tradable;
  }

  public VenueOrderChangeResult fail(String reason, Clock clock) {
    var bounded = bounded(reason);
    return toBuilder()
      .failureReason(bounded)
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(Status.PLACE_FAILED, clock, bounded);
  }

  static String bounded(String reason) {
    if (reason.length() <= MAX_REASON_LENGTH) {
      return reason;
    }
    var end = MAX_REASON_LENGTH - CUT.length();
    if (Character.isHighSurrogate(reason.charAt(end - 1))) {
      end--;
    }
    return reason.substring(0, end) + CUT;
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private void refuseUnlessInFlight() {
    if (!isInFlight()) {
      throw VenueOrderRuleViolationException.notInFlight(this);
    }
  }

  private static VenueOrderChangeResult withoutEvent(VenueOrder order) {
    return new VenueOrderChangeResult(order, null);
  }

  private VenueOrderChangeResult changeState(Status next, Clock clock, @Nullable String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new VenueOrderChangeResult(changed, action.apply(changed));
  }
}
