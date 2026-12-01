package com.cryptoswap.ledger.client;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.ApiError;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import feign.Feign;
import feign.FeignException;
import feign.Request;
import feign.Retryer;
import feign.codec.DecodeException;
import feign.codec.Decoder;
import feign.codec.Encoder;
import feign.http2client.Http2Client;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

// Translates every failure of the Feign client into a LedgerServiceException. Reads are not retried here; the
// caller decides.
public class DefaultLedgerServiceClient implements LedgerServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final LedgerServiceFeignClient feignClient;

  public DefaultLedgerServiceClient(LedgerServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  // The Feign client for ledger-service at a base URL, which may carry a path prefix.
  public static LedgerServiceFeignClient feignClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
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
      .target(LedgerServiceFeignClient.class, baseUrl.replaceAll("/+$", ""));
  }

  @Override
  public List<AccountBalanceResponse> findBalances(@Nullable Account account, @Nullable Asset asset) {
    return call(() -> feignClient.findBalances(account, asset));
  }

  @Override
  public PostingPageResponse findPostingsOfExchange(UUID exchangeId, int page, int size) {
    return call(() -> feignClient.findPostingsOfExchange(exchangeId, page, size));
  }

  private static <T> T call(Supplier<T> request) {
    try {
      return request.get();
    } catch (DecodeException e) {
      throw LedgerServiceException.unreadableAnswer(e.status(), e);
    } catch (FeignException e) {
      // Classified by status first: Feign makes any answer with Retry-After a RetryableException, and a timeout or
      // refused connection is one with no status.
      if (e.status() <= 0) {
        throw LedgerServiceException.unreachable(e);
      }
      throw LedgerServiceException.refused(e.status(), errorOf(bodyOf(e)), e);
    }
  }

  // A RetryableException keeps the answer's body on its cause.
  private static String bodyOf(FeignException e) {
    var body = e.contentUTF8();
    if (body.isEmpty() && e.getCause() instanceof FeignException cause) {
      return cause.contentUTF8();
    }
    return body;
  }

  private static @Nullable ApiError errorOf(String body) {
    try {
      return JSON.readValue(body, ApiError.class);
    } catch (JacksonException e) {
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
