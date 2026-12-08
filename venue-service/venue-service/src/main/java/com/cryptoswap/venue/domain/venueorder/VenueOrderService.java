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

@Slf4j
@Service
@RequiredArgsConstructor
public class VenueOrderService implements EventHandler<PlaceVenueOrder> {

  static final String NOT_FOUND_AFTER_AN_ATTEMPT = "an earlier attempt may have placed it, and the Venue shows no order under its client order ID";

  private final VenueOrderCommandHandler commandHandler;
  private final VenueOrderGateway venue;

  @Override
  public void handle(PlaceVenueOrder request) {
    var recorded = commandHandler.record(request);
    if (!recorded.isInFlight()) {
      return;
    }
    var order = recorded.order();
    try (var claim = new HeldClaim(recorded)) {
      if (recorded.placementAttempted()) {
        var earlier = ask(order.clientOrderId(), () -> venue.find(order));
        if (earlier.isEmpty()) {
          throw VenueOrderUnsettledException.of(order.clientOrderId(), NOT_FOUND_AFTER_AN_ATTEMPT);
        }
        log.info("Venue Order found at the Venue under its client order ID venueOrderId={}", recorded.publicId());
        settle(claim, earlier.get());
        return;
      }
      claim.update(commandHandler.recordPlacementAttempt(claim.order()));
      VenuePlacement answer;
      try {
        answer = ask(order.clientOrderId(), () -> venue.place(order));
      } catch (PlacementNotTakenException e) {
        claim.placementNotTaken();
        throw e;
      }
      settle(claim, answer);
    }
  }

  private void settle(HeldClaim claim, VenuePlacement answer) {
    var held = claim.order();
    switch (answer) {
      case VenuePlacement.Placed placed -> commandHandler.complete(held, placed.fill());
      case VenuePlacement.Rejected rejected -> commandHandler.fail(held, rejected.reason());
    }
    claim.settled();
  }

  private static <T> T ask(String clientOrderId, Supplier<T> call) {
    try {
      return call.get();
    } catch (VenueUnavailableException | VenueRefusedException e) {
      throw VenueOrderUnsettledException.of(clientOrderId, e);
    }
  }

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

    void placementNotTaken() {
      forgetPlacementAttempt = true;
    }

    @Override
    public void close() {
      if (settled) {
        return;
      }
      log.warn("Venue Order left in flight, to be tried again venueOrderId={} reference={} placementAttempted={}",
        order.publicId(), order.idempotencyReference(), !forgetPlacementAttempt && order.placementAttempted());
      commandHandler.unclaim(order, forgetPlacementAttempt);
    }
  }
}
