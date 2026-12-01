package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderUnsettledException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

// Places each Venue Order request on the Venue once (ADR-0002, ADR-0022). It records and claims the
// request first, then asks the Venue with no transaction open, then settles the order as this
// delivery last saved it. Just before the Venue is asked to place the order, it commits that a
// placement was attempted. An order an earlier delivery attempted to place is looked up at the
// Venue by its client order ID before anything else, so a redelivery never places twice: the Venue
// keeps client order IDs unique only among open orders, so this look-up, with the claim, is the
// guard. A refusal that may be the Venue's refusal of a duplicate fails the order only on a first
// attempt. Any answer that does not settle the order leaves it in flight, and the exception goes
// back to the consumer, which tries the request again and at last dead-letters it for an operator.
// A delivery that does not settle the order gives up its claim, so the next one may start at once, and
// when the Venue did not take its placement, it forgets the attempt too.
@Slf4j
@Service
@RequiredArgsConstructor
public class VenueOrderService implements EventHandler<PlaceVenueOrder> {

  static final String REFUSED_AFTER_AN_ATTEMPT = "the Venue refused a placement an earlier attempt may have made: %s";

  private final VenueOrderCommandHandler commandHandler;
  private final VenueOrders venue;

  @Override
  public void handle(PlaceVenueOrder request) {
    var recorded = commandHandler.record(request);
    if (!recorded.isInFlight()) {
      return;
    }
    // Read before this delivery marks its own attempt.
    var attemptedEarlier = recorded.placementAttempted();
    var order = recorded.order();
    try (var claim = new HeldClaim(recorded)) {
      if (attemptedEarlier) {
        var earlier = ask(order.clientOrderId(), () -> venue.find(order));
        if (earlier.isPresent()) {
          log.info("Venue Order found at the Venue under its client order ID venueOrderId={}", recorded.publicId());
          settle(claim, earlier.get(), false);
          return;
        }
      }
      claim.update(commandHandler.recordPlacementAttempt(claim.order()));
      VenuePlacement answer;
      try {
        answer = ask(order.clientOrderId(), () -> venue.place(order));
      } catch (PlacementNotTakenException e) {
        claim.placementNotTaken(!attemptedEarlier);
        throw e;
      }
      settle(claim, answer, !attemptedEarlier);
    }
  }

  // Settles the order from the Venue's answer. A refusal that may be about the client order ID
  // fails it only on a first attempt.
  private void settle(HeldClaim claim, VenuePlacement answer, boolean firstAttempt) {
    var held = claim.order();
    switch (answer) {
      case VenuePlacement.Placed placed -> commandHandler.complete(held, placed.fill());
      case VenuePlacement.Rejected rejected -> commandHandler.fail(held, rejected.reason());
      case VenuePlacement.RejectedMaybeDuplicate rejected -> {
        if (!firstAttempt) {
          throw VenueOrderUnsettledException.of(held.publicId().toString(),
            REFUSED_AFTER_AN_ATTEMPT.formatted(rejected.reason()));
        }
        commandHandler.fail(held, rejected.reason());
      }
    }
    claim.settled();
  }

  // A Venue answer that does not settle the order becomes a retryable exception, so the consumer
  // tries the request again.
  private static <T> T ask(String clientOrderId, Supplier<T> call) {
    try {
      return call.get();
    } catch (VenueUnavailableException | VenueRefusedException e) {
      throw VenueOrderUnsettledException.of(clientOrderId, e);
    }
  }

  // The claim this delivery holds on an order, as it last saved it. Closed without settling (an
  // exception left the order in flight), it gives the claim up. A failure to give it up is added to
  // the exception in flight as a suppressed one, so it masks nothing; the claim then ends on its own.
  private final class HeldClaim implements AutoCloseable {

    private VenueOrder order;
    private boolean settled;
    private boolean forgetPlacementAttempt;

    private HeldClaim(VenueOrder order) {
      this.order = order;
    }

    VenueOrder order() {
      return order;
    }

    void update(VenueOrder saved) {
      order = saved;
    }

    void settled() {
      settled = true;
    }

    // The Venue did not take this delivery's placement; forget is whether no earlier one was attempted.
    void placementNotTaken(boolean forget) {
      forgetPlacementAttempt = forget;
    }

    @Override
    public void close() {
      if (settled) {
        return;
      }
      log.warn("Venue Order left in flight, to be tried again venueOrderId={} reference={} placementAttempted={}",
        order.publicId(), order.idempotencyReference(), order.placementAttempted());
      commandHandler.unclaim(order, forgetPlacementAttempt);
    }
  }
}
