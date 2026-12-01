package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import feign.Feign;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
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
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

// Translates every failure of the Feign client into a ComplianceServiceException. A screening is not
// retried here: exchange-service retries the creation, with the same Exchange ID.
public class DefaultComplianceServiceClient implements ComplianceServiceClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final ComplianceServiceFeignClient feignClient;

  public DefaultComplianceServiceClient(ComplianceServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  // The Feign client for compliance-service at a base URL, which may carry a path prefix.
  public static ComplianceServiceFeignClient feignClient(String baseUrl, Duration connectTimeout,
    Duration readTimeout) {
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
      .target(ComplianceServiceFeignClient.class, baseUrl.replaceAll("/+$", ""));
  }

  @Override
  public ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request) {
    return call(() -> feignClient.screenRecipientAddress(request));
  }

  @Override
  public ComplianceRecordResponse getComplianceRecord(UUID exchangeId) {
    return call(() -> feignClient.getComplianceRecord(exchangeId));
  }

  @Override
  public ReviewDecisionResponse recordReviewDecision(UUID exchangeId, String idempotencyKey,
    ReviewDecisionRequest request) {
    return call(() -> feignClient.recordReviewDecision(exchangeId, idempotencyKey, request));
  }

  @Override
  public KycDocumentLinkResponse linkKycDocument(UUID exchangeId, String idempotencyKey,
    KycDocumentLinkRequest request) {
    return call(() -> feignClient.linkKycDocument(exchangeId, idempotencyKey, request));
  }

  private static <T> T call(Supplier<T> call) {
    try {
      return call.get();
    } catch (RetryableException e) {
      throw ComplianceServiceException.unreachable(e);
    } catch (DecodeException e) {
      throw ComplianceServiceException.unreadableAnswer(e.status(), e);
    } catch (FeignException e) {
      throw ComplianceServiceException.refused(e.status(), errorOf(e.contentUTF8()), e);
    }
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
