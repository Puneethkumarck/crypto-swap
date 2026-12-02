package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import tools.jackson.databind.ObjectMapper;

// compliance-service as exchange-service sees it at creation: the Recipient Address screening,
// answered from compliance-service-api's own contract types.
public class ComplianceServiceStubs {

  private final WireMockServer server;
  private final RecipientScreeningStubDefinition screening;

  public ComplianceServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.screening = new RecipientScreeningStubDefinition(objectMapper, server);
  }

  public void stubScreening(RecipientAddressScreeningRequest request, ScreeningDecisionResponse response) {
    screening.respondsWith(request, response);
  }

  public void stubScreeningError(RecipientAddressScreeningRequest request, int status, ApiError error) {
    screening.respondsWithError(request, status, error);
  }

  public int screenings(RecipientAddressScreeningRequest request) {
    return screening.calls(request);
  }

  // Every Recipient Address screening, whatever the request.
  public int screenings() {
    return server.findAll(postRequestedFor(urlPathEqualTo(RecipientScreeningStubDefinition.PATH))).size();
  }
}
