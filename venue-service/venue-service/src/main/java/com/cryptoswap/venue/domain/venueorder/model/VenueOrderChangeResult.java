package com.cryptoswap.venue.domain.venueorder.model;

import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import org.jspecify.annotations.Nullable;

public record VenueOrderChangeResult(VenueOrder venueOrder, @Nullable StateChangedEvent event) {
}
