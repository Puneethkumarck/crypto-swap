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

// One request to trade an Exchange's coins on the Venue (ADR-0002), recorded under its idempotent
// reference before the Venue is asked. PLACE_TRIGGERED while it is in flight; PLACE_COMPLETED once
// the Venue reports the order final, filled in full, in part or not at all; PLACE_FAILED when the
// Venue placed nothing. Each settlement publishes the result. A delivery that asks the Venue holds a
// claim on it until claimedUntil, so two deliveries never ask at once (ADR-0022). The publicId is the
// client order ID the Venue is given on every attempt. placementAttemptedAt is committed just before
// the Venue is asked to place it: from then on the order is looked up before it is placed again.
// sold, proceeds and venueFee are held to their Asset's decimals, never overstating what was
// received: sold and the fee are rounded up, the proceeds down. tradableRemainder is the part of what
// was not sold that a further order can still sell, rounded down and never more than the remainder.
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

    // The status shown outside venue-service; derived, never stored.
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

    // Whether the order can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  // The length of the failure_reason and status history reason columns.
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

  // Recorded in flight and claimed by the delivery that records it.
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

  // What the Venue is asked to place, under the order's client order ID.
  public MarketOrder order() {
    return new MarketOrder(publicId.toString(), pair(), amount);
  }

  // Whether the request asks for this same order. An amount equal in value is the same amount.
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

  // Whether an earlier delivery may have asked the Venue to place it.
  public boolean placementAttempted() {
    return placementAttemptedAt != null;
  }

  // What was asked and not sold; absent until the order completes.
  public @Nullable CryptoAmount unfilled() {
    return sold == null ? null : CryptoAmount.difference(amount, sold);
  }

  // The proceeds per unit sold, in the received Asset; absent when nothing was sold.
  public @Nullable BigDecimal price() {
    if (sold == null || proceeds == null || !sold.isPositive()) {
      return null;
    }
    return proceeds.value().divide(sold.value(), MathContext.DECIMAL64).stripTrailingZeros();
  }

  // Taken by a delivery that will ask the Venue about it, until now plus claim.
  public VenueOrderChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  // Given up by a delivery whose Venue call did not settle it, so the next one may take it at once.
  public VenueOrderChangeResult unclaim() {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  // Marked just before the Venue is asked to place it, and claimed again for the whole placement.
  // The first attempt's time is kept.
  public VenueOrderChangeResult recordPlacementAttempt(Clock clock, Duration claim) {
    refuseUnlessInFlight();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return withoutEvent(toBuilder()
      .placementAttemptedAt(placementAttemptedAt != null ? placementAttemptedAt : now)
      .claimedUntil(now.plus(claim))
      .build());
  }

  // The Venue did not take this delivery's placement (it limited us), and no earlier delivery
  // attempted one: the next delivery's placement is a first attempt again.
  public VenueOrderChangeResult forgetPlacementAttempt() {
    refuseUnlessInFlight();
    return withoutEvent(toBuilder().placementAttemptedAt(null).build());
  }

  // The Venue reports the order final with this fill. A figure finer than its Asset is rounded
  // toward holding more than recorded: the amount sold and the fee up, the proceeds down.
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
      .tradableRemainder(tradableOf(fill, soldAmount))
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(Status.PLACE_COMPLETED, clock, null);
  }

  // The fill's tradable remainder held to the Asset's decimals, rounded down, and never more than what
  // was asked and not sold.
  private CryptoAmount tradableOf(VenueFill fill, CryptoAmount soldAmount) {
    var tradable = CryptoAmount.roundedDown(fill.tradableRemainder(), sendAsset());
    var unfilled = CryptoAmount.difference(amount, soldAmount);
    return unfilled.isLessThan(tradable) ? unfilled : tradable;
  }

  // Nothing was placed, for the reason given, cut to MAX_REASON_LENGTH so it can always be stored.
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
