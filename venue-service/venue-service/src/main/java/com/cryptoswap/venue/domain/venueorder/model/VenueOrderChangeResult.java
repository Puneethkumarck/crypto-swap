package com.cryptoswap.venue.domain.venueorder.model;

import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import org.jspecify.annotations.Nullable;

// A changed Venue Order and the event its change publishes, if any.
public record VenueOrderChangeResult(VenueOrder venueOrder, @Nullable StateChangedEvent event) {
}
