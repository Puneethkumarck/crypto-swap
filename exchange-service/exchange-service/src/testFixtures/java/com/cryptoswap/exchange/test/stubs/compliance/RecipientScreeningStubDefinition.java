package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// POST /internal/v1/screenings/recipient-address, matched on the Exchange ID, the Asset and the
// address, with no credential (ADR-0017).
public class RecipientScreeningStubDefinition
  extends
    StubDefinition<RecipientAddressScreeningRequest, ScreeningDecisionResponse> {

  static final String PATH = "/internal/v1/screenings/recipient-address";

  RecipientScreeningStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(RecipientAddressScreeningRequest request) {
    return post(urlPathEqualTo(PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(RecipientAddressScreeningRequest request) {
    return postRequestedFor(urlPathEqualTo(PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }
}
