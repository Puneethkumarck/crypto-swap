package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

// The client exchange-service uses to ask venue-service for a quote. It calls an internal route
// with no credential and needs only venue-service's base URL (ADR-0017).
public class VenueClient {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final int SERVICE_UNAVAILABLE = 503;

  private final URI baseUri;
  private final Duration timeout;
  private final HttpClient httpClient;

  public VenueClient(URI baseUri, Duration timeout) {
    this.baseUri = baseUri;
    this.timeout = timeout;
    // HTTP/1.1: the JDK client's cleartext HTTP/2 upgrade is reset by some servers, WireMock among them.
    this.httpClient = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(timeout)
      .build();
  }

  public QuoteResult quote(Asset send, Asset receive) {
    var request = HttpRequest.newBuilder(baseUri.resolve(VenueRoutes.QUOTES + "?send=" + send + "&receive=" + receive))
      .timeout(timeout)
      .header("Accept", "application/json")
      .GET()
      .build();
    var response = send(request);
    if (response.statusCode() == 200) {
      return new QuoteResult.Quoted(JSON.readValue(response.body(), VenueQuoteResponse.class));
    }
    var error = errorOf(response.body());
    if (response.statusCode() == SERVICE_UNAVAILABLE && error != null
      && ApiError.VENUE_UNAVAILABLE.equals(error.code())) {
      return new QuoteResult.VenueUnavailable();
    }
    throw new VenueServiceException(response.statusCode(), error);
  }

  private HttpResponse<String> send(HttpRequest request) {
    try {
      return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException e) {
      throw new VenueServiceException("venue-service could not be reached", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new VenueServiceException("Interrupted while calling venue-service", e);
    }
  }

  private static @Nullable ApiError errorOf(String body) {
    if (body.isBlank()) {
      return null;
    }
    try {
      return JSON.readValue(body, ApiError.class);
    } catch (JacksonException e) {
      return null;
    }
  }
}
