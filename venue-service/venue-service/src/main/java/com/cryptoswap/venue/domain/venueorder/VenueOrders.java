package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import java.util.Optional;

// The Venue's order book for our account. Both calls throw VenueUnavailableException when the Venue
// gives no answer that settles the order (a timeout, a 5xx, an unreadable answer, an order not yet
// final, a fee in a coin the order does not receive), and the look-up VenueRefusedException when the
// Venue refuses our configuration.
public interface VenueOrders {

  // Places the market order under its client order ID. Throws PlacementNotTakenException when the
  // Venue provably did not take it: it refused the request before executing it (any 4xx but the
  // refusals of the order itself, which are Rejected), or the request was never sent.
  VenuePlacement place(MarketOrder order);

  // The Venue's record of the order under its client order ID, or empty when it has none.
  Optional<VenuePlacement> find(MarketOrder order);
}
