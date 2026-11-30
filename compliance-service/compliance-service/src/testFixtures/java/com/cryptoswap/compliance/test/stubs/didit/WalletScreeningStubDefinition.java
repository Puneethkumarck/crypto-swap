package com.cryptoswap.compliance.test.stubs.didit;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.compliance.test.stubs.StubDefinition;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// POST /v3/wallet-screening/, matched on the body and the API key header.
public class WalletScreeningStubDefinition extends StubDefinition<WalletScreeningRequest, WalletScreeningAnswer> {

  static final String PATH = "/v3/wallet-screening/";

  WalletScreeningStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(WalletScreeningRequest request) {
    return post(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(DiditStubs.API_KEY))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }

  @Override
  protected RequestPatternBuilder requested(WalletScreeningRequest request) {
    return postRequestedFor(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(DiditStubs.API_KEY))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }
}
