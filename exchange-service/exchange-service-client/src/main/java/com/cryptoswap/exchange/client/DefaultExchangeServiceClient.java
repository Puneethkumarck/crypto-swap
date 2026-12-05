package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.RefundAddressRequest;
import com.cryptoswap.exchange.api.model.Side;
import feign.Feign;
import feign.FeignException;
import feign.Request;
import feign.Retryer;
import feign.codec.DecodeException;
import feign.codec.Decoder;
import feign.codec.Encoder;
import feign.http2client.Http2Client;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

// Translates every failure of the Feign client into an ExchangeServiceException, except the
// Venue-unavailable 503, which is a VenueUnavailableException the caller may retry. Nothing is
// retried here: the caller decides.
@Slf4j
class DefaultExchangeServiceClient implements ExchangeServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final int SERVICE_UNAVAILABLE = 503;

  private final ExchangeServiceFeignClient feignClient;

  DefaultExchangeServiceClient(ExchangeServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  // The Feign client for exchange-service at a base URL, which may carry a path prefix. The JDK
  // HTTP client keeps the body of every error answer, a 401 included.
  static ExchangeServiceFeignClient feignClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    // HTTP/1.1: the JDK client's cleartext HTTP/2 upgrade is reset by some servers.
    var httpClient = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(connectTimeout)
      .build();
    return Feign.builder()
      .client(new Http2Client(httpClient))
      .contract(new SpringMvcContract())
      .encoder(jsonEncoder())
      .decoder(jsonDecoder())
      .retryer(Retryer.NEVER_RETRY)
      .options(new Request.Options(connectTimeout.toMillis(), TimeUnit.MILLISECONDS, readTimeout.toMillis(),
        TimeUnit.MILLISECONDS, true))
      .target(ExchangeServiceFeignClient.class, baseUrl.replaceAll("/+$", ""));
  }

  @Override
  public List<AssetResponse> assets() {
    return call(feignClient::assets);
  }

  @Override
  public List<PairResponse> pairs() {
    return call(feignClient::pairs);
  }

  @Override
  public LimitsResponse limits(Asset send, Asset receive) {
    return call(() -> feignClient.limits(send, receive));
  }

  @Override
  public EstimateResponse estimate(Asset send, Asset receive, Side side, String amount) {
    return call(() -> feignClient.estimate(send, receive, side, amount));
  }

  @Override
  public ExchangeResponse createExchange(String idempotencyKey, String clientIp, CreateExchangeRequest request) {
    return call(() -> feignClient.createExchange(idempotencyKey, clientIp, request));
  }

  @Override
  public ExchangeResponse exchange(UUID exchangeId) {
    return call(() -> feignClient.exchange(exchangeId));
  }

  @Override
  public ExchangeResponse giveRefundAddress(UUID exchangeId, String idempotencyKey, RefundAddressRequest request) {
    return call(() -> feignClient.giveRefundAddress(exchangeId, idempotencyKey, request));
  }

  @Override
  public ExchangeResponse answerApproval(UUID exchangeId, String idempotencyKey, ApprovalRequest request) {
    return call(() -> feignClient.answerApproval(exchangeId, idempotencyKey, request));
  }

  // A FeignException without an HTTP status is a timeout or a refused connection, and one whose body
  // broke off for an I/O failure after the headers (a reset, a broken chunk or a read timeout) is no
  // answer either: Feign gives it the status of the headers that came. Any other with a status is an
  // answer, whatever its type (Feign makes an answer with Retry-After a RetryableException).
  private static <T> T call(Supplier<T> request) {
    try {
      return request.get();
    } catch (DecodeException e) {
      if (brokenOff(e)) {
        throw ExchangeServiceException.unreachable(e);
      }
      throw ExchangeServiceException.unreadableAnswer(e.status(), e);
    } catch (FeignException e) {
      if (e.status() <= 0 || brokenOff(e)) {
        throw ExchangeServiceException.unreachable(e);
      }
      var error = errorOf(e);
      if (e.status() == SERVICE_UNAVAILABLE && error != null && VenueUnavailableException.CODE.equals(error.code())) {
        throw new VenueUnavailableException(error, e);
      }
      if (e.status() == SERVICE_UNAVAILABLE && error != null
        && ServiceUnavailableException.CODE.equals(error.code())) {
        throw new ServiceUnavailableException(error, e);
      }
      throw ExchangeServiceException.refused(e.status(), error, e);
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

  // A RetryableException made from an answer keeps the answer's body on its cause.
  private static @Nullable ApiError errorOf(FeignException exception) {
    var body = exception.contentUTF8();
    if (body.isBlank() && exception.getCause() instanceof FeignException answer) {
      body = answer.contentUTF8();
    }
    if (body.isBlank()) {
      return null;
    }
    try {
      return JSON.readValue(body, ApiError.class);
    } catch (JacksonException e) {
      log.warn("exchange-service answered status={} with a body that is not an ApiError", exception.status(), e);
      return null;
    }
  }

  private static Encoder jsonEncoder() {
    return (body, bodyType, template) -> template.body(JSON.writeValueAsBytes(body), StandardCharsets.UTF_8);
  }

  private static Decoder jsonDecoder() {
    return (response, type) -> {
      try (var body = response.body().asInputStream()) {
        return JSON.readValue(body, JSON.constructType(type));
      }
    };
  }
}
