package com.cryptoswap.exchange.test.stubs.venue;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// GET /internal/v1/quotes?send=&receive=, matched on the pair and on carrying no credential (ADR-0017).
public class QuoteStubDefinition extends StubDefinition<QuoteQuery, VenueQuoteResponse> {

  QuoteStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(QuoteQuery query) {
    return get(urlPathEqualTo(VenueRoutes.QUOTES))
      .withQueryParam("send", equalTo(query.send()))
      .withQueryParam("receive", equalTo(query.receive()))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(QuoteQuery query) {
    return getRequestedFor(urlPathEqualTo(VenueRoutes.QUOTES))
      .withQueryParam("send", equalTo(query.send()))
      .withQueryParam("receive", equalTo(query.receive()));
  }
}
