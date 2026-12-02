package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;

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

  // A creation makes its Exchange ID at random: decide for whichever Exchange asks.
  public void stubScreeningForAnyExchange(Asset asset, String address, Decision decision) {
    screening.respondsForAnyExchange(asset, address, decision);
  }

  public void stubScreeningForAnyExchangeLate(Asset asset, String address, Decision decision, Duration delay) {
    screening.respondsForAnyExchange(asset, address, decision, delay);
  }

  public void stubScreeningFailureForAnyExchange(int status) {
    screening.failsForAnyExchange(status);
  }

  public void stubScreeningError(RecipientAddressScreeningRequest request, int status, ApiError error) {
    screening.respondsWithError(request, status, error);
  }

  public void stubScreeningFault(RecipientAddressScreeningRequest request) {
    stubScreeningFault(request, Fault.CONNECTION_RESET_BY_PEER);
  }

  public void stubScreeningFault(RecipientAddressScreeningRequest request, Fault fault) {
    screening.respondsWithFault(request, fault);
  }

  public int screenings(RecipientAddressScreeningRequest request) {
    return screening.calls(request);
  }

  // Every Recipient Address screening, whatever the request.
  public int screenings() {
    return server.findAll(postRequestedFor(urlPathEqualTo(RecipientScreeningStubDefinition.PATH))).size();
  }
}
