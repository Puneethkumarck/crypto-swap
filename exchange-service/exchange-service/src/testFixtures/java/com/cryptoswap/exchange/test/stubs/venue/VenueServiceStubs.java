package com.cryptoswap.exchange.test.stubs.venue;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;

// venue-service as exchange-service sees it: the quote route of venue-service-api, answered from
// venue-service's own contract types.
public class VenueServiceStubs {

  private final ObjectMapper objectMapper;
  private final WireMockServer server;

  public VenueServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
  }

  public void stubQuote(VenueQuoteResponse quote) {
    stubQuote(quote, Duration.ZERO);
  }

  public void stubQuote(VenueQuoteResponse quote, Duration delay) {
    server.stubFor(get(urlPathEqualTo(VenueRoutes.QUOTES))
      .withQueryParam("send", equalTo(quote.send().name()))
      .withQueryParam("receive", equalTo(quote.receive().name()))
      .willReturn(okJson(objectMapper.writeValueAsString(quote)).withFixedDelay((int) delay.toMillis())));
  }

  public void stubError(int status, ApiError error) {
    server.stubFor(get(urlPathEqualTo(VenueRoutes.QUOTES))
      .willReturn(jsonResponse(objectMapper.writeValueAsString(error), status)));
  }

  public void stubBody(int status, String body) {
    server.stubFor(get(urlPathEqualTo(VenueRoutes.QUOTES))
      .willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubConnectionReset() {
    server.stubFor(get(urlPathEqualTo(VenueRoutes.QUOTES))
      .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public int quoteQueries() {
    return server.findAll(getRequestedFor(urlPathEqualTo(VenueRoutes.QUOTES))).size();
  }

  public int quoteQueries(String send, String receive) {
    return server.findAll(getRequestedFor(urlPathEqualTo(VenueRoutes.QUOTES))
      .withQueryParam("send", equalTo(send)).withQueryParam("receive", equalTo(receive))).size();
  }
}
