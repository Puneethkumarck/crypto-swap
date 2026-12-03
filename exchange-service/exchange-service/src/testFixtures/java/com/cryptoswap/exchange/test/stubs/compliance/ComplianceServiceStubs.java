package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;

// compliance-service as exchange-service sees it: the Recipient Address screening at creation and the compliance
// record the Ops Console reads (#36), answered from compliance-service-api's own contract types.
public class ComplianceServiceStubs {

  private final WireMockServer server;
  private final RecipientScreeningStubDefinition screening;
  private final ComplianceRecordStubDefinition record;

  public ComplianceServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.screening = new RecipientScreeningStubDefinition(objectMapper, server);
    this.record = new ComplianceRecordStubDefinition(objectMapper, server);
  }

  // The Exchange's compliance record, read for the Ops Console (#36).
  public void stubComplianceRecord(UUID exchangeId, ComplianceRecordResponse response) {
    record.respondsWith(exchangeId, response);
  }

  public void stubComplianceRecordError(UUID exchangeId, int status, ApiError error) {
    record.respondsWithError(exchangeId, status, error);
  }

  public void stubComplianceRecordBody(UUID exchangeId, int status, String body) {
    record.respondsWithBody(exchangeId, status, body);
  }

  public void stubComplianceRecordFault(UUID exchangeId, Fault fault) {
    record.respondsWithFault(exchangeId, fault);
  }

  public int complianceRecordReads(UUID exchangeId) {
    return record.calls(exchangeId);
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

  // Any status with the body as it is: a 200 or 3xx answer that cannot be used.
  public void stubScreeningBody(RecipientAddressScreeningRequest request, int status, String body) {
    screening.respondsWithBody(request, status, body);
  }

  // The same answer to whichever Exchange asks, such as a decision about one Exchange given to every other.
  public void stubScreeningAnswerForAnyExchange(ScreeningDecisionResponse response) {
    screening.respondsToAnyExchangeWith(response);
  }

  // A creation makes its Exchange ID at random: answer whichever Exchange asks, without a decision.
  public void stubScreeningWithoutADecisionForAnyExchange() {
    screening.respondsWithoutADecisionForAnyExchange();
  }

  // compliance-service answers the status once, then the decision.
  public void stubScreeningFailingOnceThen(RecipientAddressScreeningRequest request, int status,
    ScreeningDecisionResponse response) {
    screening.failsOnceThenRespondsWith(request, status, response);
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
