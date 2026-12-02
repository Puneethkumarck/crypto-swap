package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;

// GET /internal/v1/compliance-records/{exchangeId}, matched on the Exchange ID and on carrying no credential
// (ADR-0017).
public class ComplianceRecordStubDefinition extends StubDefinition<UUID, ComplianceRecordResponse> {

  ComplianceRecordStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  static String path(UUID exchangeId) {
    return "/internal/v1/compliance-records/" + exchangeId;
  }

  @Override
  protected MappingBuilder requestMatcher(UUID exchangeId) {
    return get(urlPathEqualTo(path(exchangeId))).withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(UUID exchangeId) {
    return getRequestedFor(urlPathEqualTo(path(exchangeId)));
  }
}
