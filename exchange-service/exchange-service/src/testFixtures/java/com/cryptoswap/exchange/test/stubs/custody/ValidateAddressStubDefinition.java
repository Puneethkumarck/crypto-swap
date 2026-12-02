package com.cryptoswap.exchange.test.stubs.custody;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// POST /internal/v1/address-validations, matched on the Asset and the address, with no credential
// (ADR-0017).
public class ValidateAddressStubDefinition extends StubDefinition<ValidateAddressRequest, AddressValidationResponse> {

  static final String PATH = "/internal/v1/address-validations";

  ValidateAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(ValidateAddressRequest request) {
    return post(urlPathEqualTo(PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(ValidateAddressRequest request) {
    return postRequestedFor(urlPathEqualTo(PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }
}
