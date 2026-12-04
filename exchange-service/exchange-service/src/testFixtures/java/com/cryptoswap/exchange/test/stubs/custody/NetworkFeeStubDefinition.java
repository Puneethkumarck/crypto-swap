package com.cryptoswap.exchange.test.stubs.custody;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// GET /internal/v1/network-fees/{asset}, matched on the Asset, with no credential (ADR-0017).
public class NetworkFeeStubDefinition extends StubDefinition<AssetCode, NetworkFeeResponse> {

  static final String PATH = "/internal/v1/network-fees/";

  NetworkFeeStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(AssetCode asset) {
    return get(urlPathEqualTo(PATH + asset.name())).withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(AssetCode asset) {
    return getRequestedFor(urlPathEqualTo(PATH + asset.name()));
  }
}
