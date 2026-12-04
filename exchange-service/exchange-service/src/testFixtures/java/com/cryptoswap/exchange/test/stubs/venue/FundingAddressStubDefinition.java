package com.cryptoswap.exchange.test.stubs.venue;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// GET /internal/v1/funding-addresses?asset=, matched on the Asset and on carrying no credential (ADR-0017).
public class FundingAddressStubDefinition extends StubDefinition<Asset, FundingAddressResponse> {

  FundingAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(Asset asset) {
    return get(urlPathEqualTo(VenueRoutes.FUNDING_ADDRESSES))
      .withQueryParam("asset", equalTo(asset.name()))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(Asset asset) {
    return getRequestedFor(urlPathEqualTo(VenueRoutes.FUNDING_ADDRESSES))
      .withQueryParam("asset", equalTo(asset.name()));
  }
}
