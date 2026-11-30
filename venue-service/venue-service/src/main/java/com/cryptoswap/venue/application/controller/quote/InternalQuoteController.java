package com.cryptoswap.venue.application.controller.quote;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.cryptoswap.venue.application.controller.quote.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.domain.quote.VenueQuoteService;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Internal route (ADR-0017): exchange-service asks here for what an Estimate needs.
@RestController
@RequiredArgsConstructor
class InternalQuoteController {

  private final VenueQuoteService venueQuoteService;
  private final VenueQuoteMapper mapper;

  @GetMapping(VenueRoutes.QUOTES)
  VenueQuoteResponse quote(@RequestParam Asset send, @RequestParam Asset receive) {
    var pair = new Pair(mapper.toDomain(send), mapper.toDomain(receive));
    return mapper.toResponse(venueQuoteService.quote(pair));
  }
}
