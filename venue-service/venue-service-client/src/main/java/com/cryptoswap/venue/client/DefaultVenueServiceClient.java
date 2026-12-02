package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import feign.FeignException;
import feign.codec.DecodeException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

class DefaultVenueServiceClient implements VenueServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final int SERVICE_UNAVAILABLE = 503;
  private static final String QUOTE = "quote";
  private static final String FUNDING_ADDRESS = "funding address";

  private final VenueServiceFeignClient feignClient;

  DefaultVenueServiceClient(VenueServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  // A FeignException without an HTTP status is a timeout or a refused connection, and one whose body
  // could not be read for an I/O failure (a reset, a broken chunk or a read timeout after the status
  // line) is no answer either: Feign gives it the status of the headers that came. Any other with a
  // status is an answer, read by its status and body whatever its type: Feign makes an error answer
  // that carries Retry-After a RetryableException.
  @Override
  public VenueQuoteResponse quote(Asset send, Asset receive) {
    return call(QUOTE, () -> complete(feignClient.quote(send, receive)));
  }

  @Override
  public FundingAddressResponse fundingAddress(Asset asset) {
    return call(FUNDING_ADDRESS, () -> complete(feignClient.fundingAddress(asset)));
  }

  private static <T> T call(String asked, Supplier<T> request) {
    try {
      return request.get();
    } catch (FeignException e) {
      if (e.status() <= 0 || brokenOff(e)) {
        throw VenueServiceException.unreachable(e);
      }
      if (e instanceof DecodeException) {
        throw VenueServiceException.without(asked, e.status(), e);
      }
      var error = errorOf(e);
      var unavailable = error.filter(apiError -> VenueUnavailableException.CODE.equals(apiError.code()));
      if (e.status() == SERVICE_UNAVAILABLE && unavailable.isPresent()) {
        throw new VenueUnavailableException(unavailable.get(), e);
      }
      throw VenueServiceException.refused(e.status(), error.orElse(null));
    }
  }

  // Jackson 3 reports a body that is not JSON with its own unchecked exceptions, so an IOException in
  // the chain is the connection failing while the body was read.
  private static boolean brokenOff(FeignException exception) {
    for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof IOException) {
        return true;
      }
    }
    return false;
  }

  // A 200 whose body lacks a field, or an amount its value or Asset, is not a quote.
  private static VenueQuoteResponse complete(@Nullable VenueQuoteResponse quote) {
    if (quote == null
      || Stream.of(quote.send(), quote.receive(), quote.price(), quote.venueFeeRate()).anyMatch(field -> field == null)
      || Stream.of(quote.minimum(), quote.maximum(), quote.networkFee()).anyMatch(amount -> !complete(amount))) {
      throw VenueServiceException.without(QUOTE, 200, null);
    }
    return quote;
  }

  // A 200 whose body lacks the Asset or the address is not a funding address.
  private static FundingAddressResponse complete(@Nullable FundingAddressResponse address) {
    if (address == null || address.asset() == null || address.address() == null || address.address().isBlank()) {
      throw VenueServiceException.without(FUNDING_ADDRESS, 200, null);
    }
    return address;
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
