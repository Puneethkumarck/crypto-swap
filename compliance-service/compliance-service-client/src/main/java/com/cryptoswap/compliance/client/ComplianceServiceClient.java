package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

// The client exchange-service uses to call compliance-service. Internal routes are admitted by the
// private network, so it sends no credential (ADR-0017).
public class ComplianceServiceClient {

  private static final String RECIPIENT_ADDRESS_PATH = "/internal/v1/screenings/recipient-address";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final URI baseUri;
  private final Duration timeout;
  private final HttpClient httpClient;

  public ComplianceServiceClient(URI baseUri, Duration timeout) {
    this.baseUri = baseUri;
    this.timeout = timeout;
    this.httpClient = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(timeout)
      .build();
  }

  public ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest screening) {
    var request = HttpRequest.newBuilder(baseUri.resolve(RECIPIENT_ADDRESS_PATH))
      .timeout(timeout)
      .header("Content-Type", "application/json")
      .header("Accept", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(screening)))
      .build();
    var response = send(request);
    if (response.statusCode() != 200) {
      throw new ComplianceServiceException(response.statusCode(), errorOf(response.body()));
    }
    return JSON.readValue(response.body(), ScreeningDecisionResponse.class);
  }

  private HttpResponse<String> send(HttpRequest request) {
    try {
      return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException e) {
      throw new ComplianceServiceException("compliance-service could not be reached", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ComplianceServiceException("Interrupted while calling compliance-service", e);
    }
  }

  private static @Nullable ApiError errorOf(String body) {
    try {
      return JSON.readValue(body, ApiError.class);
    } catch (JacksonException e) {
      return null;
    }
  }
}
