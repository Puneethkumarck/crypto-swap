package com.cryptoswap.exchange.test.stubs.custody;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// PUT /internal/v1/exchanges/{exchangeId}/deposit-address, matched on the Exchange ID and the Asset,
// with no credential (ADR-0017).
public class AssignDepositAddressStubDefinition
  extends
    StubDefinition<DepositAddressAssignment, DepositAddressResponse> {

  AssignDepositAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  static String path(DepositAddressAssignment assignment) {
    return "/internal/v1/exchanges/%s/deposit-address".formatted(assignment.exchangeId());
  }

  @Override
  protected MappingBuilder requestMatcher(DepositAddressAssignment assignment) {
    return put(urlPathEqualTo(path(assignment)))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(assignment.request())))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(DepositAddressAssignment assignment) {
    return putRequestedFor(urlPathEqualTo(path(assignment)))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(assignment.request())));
  }
}
