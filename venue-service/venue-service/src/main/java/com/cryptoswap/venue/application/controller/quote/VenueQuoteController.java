package com.cryptoswap.venue.application.controller.quote;

import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.cryptoswap.venue.domain.quote.Pair;
import com.cryptoswap.venue.domain.quote.VenueQuoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class VenueQuoteController {

  private final VenueQuoteService venueQuoteService;
  private final VenueQuoteMapper mapper;

  @GetMapping(VenueRoutes.QUOTES)
  VenueQuoteResponse quote(@RequestParam String send, @RequestParam String receive) {
    var pair = new Pair(mapper.toAsset(send), mapper.toAsset(receive));
    return mapper.toResponse(venueQuoteService.quote(pair));
  }
}
