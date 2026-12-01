package com.cryptoswap.venue.application.controller.quote;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.cryptoswap.venue.application.controller.quote.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.VenueQuoteService;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.WebAsyncTask;

// Internal route (ADR-0017): exchange-service asks here for what an Estimate needs. A quote takes
// up to four Venue calls, each tried up to three times, so it answers within the quote budget
// whatever the Venue does: past it, the Venue counts as unavailable (ADR-0019) and the caller, whose
// client reads for longer (13 s; Tomcat checks the budget once a second), gets the 503 rather than
// its own timeout.
@RestController
class InternalQuoteController {

  private final VenueQuoteService venueQuoteService;
  private final VenueQuoteMapper mapper;
  private final Duration quoteTimeout;

  InternalQuoteController(VenueQuoteService venueQuoteService, VenueQuoteMapper mapper,
    @Value("${application.quote.timeout}") Duration quoteTimeout) {
    this.venueQuoteService = venueQuoteService;
    this.mapper = mapper;
    this.quoteTimeout = quoteTimeout;
  }

  @GetMapping(VenueRoutes.QUOTES)
  WebAsyncTask<VenueQuoteResponse> quote(@RequestParam Asset send, @RequestParam Asset receive) {
    var pair = new Pair(mapper.toDomain(send), mapper.toDomain(receive));
    var task = new WebAsyncTask<>(quoteTimeout.toMillis(), () -> mapper.toResponse(venueQuoteService.quote(pair)));
    task.onTimeout(() -> {
      throw VenueUnavailableException.noAnswerWithin(quoteTimeout);
    });
    return task;
  }
}
