package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoFeeEstimateResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

// Keyed by the wallet's coin, whose fee estimate is asked.
public class FeeEstimateStubDefinition extends StubDefinition<String, BitGoFeeEstimateResponse> {

  public FeeEstimateStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(String coin) {
    return get(urlEqualTo(path(coin)))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN));
  }

  public static String path(String coin) {
    return "/api/v2/%s/tx/fee".formatted(coin);
  }
}
