package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

class DefaultVenueServiceClient implements VenueServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final int SERVICE_UNAVAILABLE = 503;
  // venue-service's code for an unavailable Venue; its business tests check that the two agree.
  private static final String VENUE_UNAVAILABLE = "CSW-VEN-0003";

  private final VenueServiceFeignClient feignClient;

  DefaultVenueServiceClient(VenueServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  @Override
  public QuoteResult quote(Asset send, Asset receive) {
    try {
      return new QuoteResult.Quoted(complete(feignClient.quote(send, receive)));
    } catch (RetryableException e) {
      throw VenueServiceException.unreachable(e);
    } catch (DecodeException e) {
      throw VenueServiceException.notAQuote(e.status(), e);
    } catch (FeignException e) {
      var error = errorOf(e);
      if (e.status() == SERVICE_UNAVAILABLE
        && error.map(ApiError::code).filter(VENUE_UNAVAILABLE::equals).isPresent()) {
        return new QuoteResult.VenueUnavailable();
      }
      throw VenueServiceException.refused(e.status(), error.orElse(null));
    }
  }

  // A 200 whose body lacks a field is not a quote.
  private static VenueQuoteResponse complete(@Nullable VenueQuoteResponse quote) {
    if (quote == null || Stream.of(quote.send(), quote.receive(), quote.price(), quote.minimum(), quote.maximum(),
      quote.venueFeeRate(), quote.networkFee()).anyMatch(field -> field == null)) {
      throw VenueServiceException.notAQuote(200, null);
    }
    return quote;
  }

  private static Optional<ApiError> errorOf(FeignException exception) {
    var body = exception.contentUTF8();
    if (body.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.ofNullable(JSON.readValue(body, ApiError.class));
    } catch (JacksonException e) {
      return Optional.empty();
    }
  }
}
