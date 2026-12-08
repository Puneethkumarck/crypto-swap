package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import java.util.Optional;

public interface VenueOrderGateway {

  VenuePlacement place(MarketOrder order);

  Optional<VenuePlacement> find(MarketOrder order);
}
