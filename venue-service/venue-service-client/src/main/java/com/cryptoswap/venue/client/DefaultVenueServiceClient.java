package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import feign.FeignException;
import feign.codec.DecodeException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

class DefaultVenueServiceClient implements VenueServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final int SERVICE_UNAVAILABLE = 503;

  private final VenueServiceFeignClient feignClient;

  DefaultVenueServiceClient(VenueServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  // A FeignException without an HTTP status is a timeout or a refused connection. One with a status
  // is an answer, read by its status and body whatever its type: Feign makes an error answer that
  // carries Retry-After a RetryableException.
  @Override
  public VenueQuoteResponse quote(Asset send, Asset receive) {
    try {
      return complete(feignClient.quote(send, receive));
    } catch (DecodeException e) {
      throw VenueServiceException.notAQuote(e.status(), e);
    } catch (FeignException e) {
      if (e.status() <= 0) {
        throw VenueServiceException.unreachable(e);
      }
      var error = errorOf(e);
      var unavailable = error.filter(apiError -> VenueUnavailableException.CODE.equals(apiError.code()));
      if (e.status() == SERVICE_UNAVAILABLE && unavailable.isPresent()) {
        throw new VenueUnavailableException(unavailable.get(), e);
      }
      throw VenueServiceException.refused(e.status(), error.orElse(null));
    }
  }

  // A 200 whose body lacks a field, or an amount its value or Asset, is not a quote.
  private static VenueQuoteResponse complete(@Nullable VenueQuoteResponse quote) {
    if (quote == null
      || Stream.of(quote.send(), quote.receive(), quote.price(), quote.venueFeeRate()).anyMatch(field -> field == null)
      || Stream.of(quote.minimum(), quote.maximum(), quote.networkFee()).anyMatch(amount -> !complete(amount))) {
      throw VenueServiceException.notAQuote(200, null);
    }
    return quote;
  }

  private static boolean complete(@Nullable CryptoAmountResponse amount) {
    return amount != null && amount.value() != null && amount.asset() != null;
  }

  // A RetryableException made from an answer keeps the answer's body on its cause.
  private static Optional<ApiError> errorOf(FeignException exception) {
    var body = exception.contentUTF8();
    if (body.isBlank() && exception.getCause() instanceof FeignException answer) {
      body = answer.contentUTF8();
    }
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
