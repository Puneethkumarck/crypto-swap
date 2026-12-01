package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderNotFoundException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRaceException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.VenueOrderChangeResult;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrderClaim;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of a Venue Order. None calls the Venue: VenueOrderService does, between
// them, with no transaction open. A step that changes an order this delivery holds is given the
// order as the delivery last saved it, so the save fails on its version when another delivery took
// the order since. An order settles and its result is written to the outbox in one commit.
@Slf4j
@Service
@RequiredArgsConstructor
public class VenueOrderCommandHandler {

  private final VenueOrderRepository repository;
  private final EventPublisher<StateChangedEvent> publisher;
  private final VenueOrderClaim claim;
  private final Clock clock;

  // The order, recorded and claimed by this delivery when it is new; claimed again when it is still
  // in flight and no other delivery holds it; as it is when it has settled. A reference reused for
  // another order is refused, and one claimed by another delivery throws a retryable
  // VenueOrderRaceException.
  @Transactional
  public VenueOrder record(PlaceVenueOrder request) {
    var existing = repository.findByReference(request.idempotencyReference());
    if (existing.isEmpty()) {
      var created = repository.save(VenueOrder.createNew(request, clock, claim.duration()));
      log.info("Venue Order requested venueOrderId={} reference={} exchangeId={} amount={} sendAsset={} "
        + "receiveAsset={}", created.publicId(), created.idempotencyReference(), created.exchangeId(),
        created.amount().value().toPlainString(), created.sendAsset(), created.receiveAsset());
      return created;
    }
    var order = existing.get();
    if (!order.matches(request)) {
      log.error("Venue Order reference reused for another order reference={} venueOrderId={}",
        request.idempotencyReference(), order.publicId());
      throw IdempotencyException.referenceUsedForAnotherOrder(request.idempotencyReference());
    }
    if (!order.isInFlight()) {
      log.info("Venue Order already settled venueOrderId={} reference={} status={}", order.publicId(),
        order.idempotencyReference(), order.getCurrentState());
      return order;
    }
    if (order.isClaimedAt(clock.instant())) {
      throw VenueOrderRaceException.inProgress(order.idempotencyReference());
    }
    log.info("Venue Order in flight resumed venueOrderId={} reference={} placementAttempted={}", order.publicId(),
      order.idempotencyReference(), order.placementAttempted());
    return repository.save(order.claim(clock, claim.duration()).venueOrder());
  }

  // Commits, just before the Venue is asked to place the order, that it may be placed, and claims it
  // again for the whole placement. From then on the order is looked up before it is placed again.
  @Transactional
  public VenueOrder recordPlacementAttempt(VenueOrder held) {
    var attempted = repository.save(held.recordPlacementAttempt(clock, claim.duration()).venueOrder());
    log.info("Venue Order placement attempted venueOrderId={} reference={} placementAttemptedAt={} claimedUntil={}",
      attempted.publicId(), attempted.idempotencyReference(), attempted.placementAttemptedAt(),
      attempted.claimedUntil());
    return attempted;
  }

  @Transactional
  public void complete(VenueOrder held, VenueFill fill) {
    settle(held, order -> order.complete(fill, clock));
  }

  @Transactional
  public void fail(VenueOrder held, String reason) {
    settle(held, order -> order.fail(reason, clock));
  }

  // Lets the next delivery take the order at once, after a Venue call that did not settle it. Only
  // the claim this delivery holds is given up: one another delivery took since is left alone. When
  // the Venue did not take this delivery's placement and no earlier one was attempted, the attempt
  // is forgotten too, so the next delivery's placement is a first attempt.
  @Transactional
  public void unclaim(VenueOrder held, boolean forgetPlacementAttempt) {
    repository.findByPublicId(held.publicId())
      .filter(VenueOrder::isInFlight)
      .filter(current -> Objects.equals(current.claimedUntil(), held.claimedUntil()))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().venueOrder();
        repository.save(forgetPlacementAttempt ? unclaimed.forgetPlacementAttempt().venueOrder() : unclaimed);
      });
  }

  private void settle(VenueOrder held, Function<VenueOrder, VenueOrderChangeResult> change) {
    var publicId = held.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> VenueOrderNotFoundException.of(publicId));
    if (!current.isInFlight()) {
      log.info("Venue Order already settled venueOrderId={} status={}", publicId, current.getCurrentState());
      return;
    }
    var result = change.apply(held);
    var saved = repository.save(result.venueOrder());
    publisher.publish(result.event());
    if (saved.getCurrentState() == VenueOrder.Status.PLACE_COMPLETED) {
      log.info("Venue Order filled venueOrderId={} reference={} exchangeId={} venueOrderReference={} sold={} "
        + "unfilled={} proceeds={} venueFee={}", saved.publicId(), saved.idempotencyReference(), saved.exchangeId(),
        saved.venueOrderReference(), plain(saved.sold()), plain(saved.unfilled()), plain(saved.proceeds()),
        plain(saved.venueFee()));
    } else {
      log.warn("Venue Order failed venueOrderId={} reference={} exchangeId={} reason={}", saved.publicId(),
        saved.idempotencyReference(), saved.exchangeId(), saved.failureReason());
    }
  }

  private static String plain(@Nullable CryptoAmount amount) {
    return amount == null ? "none" : amount.value().toPlainString();
  }
}
