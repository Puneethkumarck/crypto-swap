package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;

// POST /internal/v1/screenings/recipient-address, matched on the Exchange ID, the Asset and the
// address, with no credential (ADR-0017). A creation makes its Exchange ID at random, so a stub can
// also answer for any Exchange ID, echoing it back as compliance-service does.
public class RecipientScreeningStubDefinition
  extends
    StubDefinition<RecipientAddressScreeningRequest, ScreeningDecisionResponse> {

  static final String PATH = "/internal/v1/screenings/recipient-address";
  private static final String RECOVERY = "compliance-service recovers";
  private static final String RECOVERED = "recovered";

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

  // Answers the status once with an empty body, then the decision.
  public void failsOnceThenRespondsWith(RecipientAddressScreeningRequest request, int status,
    ScreeningDecisionResponse response) {
    server.stubFor(requestMatcher(request).inScenario(RECOVERY).whenScenarioStateIs(Scenario.STARTED)
      .willReturn(aResponse().withStatus(status))
      .willSetStateTo(RECOVERED));
    server.stubFor(requestMatcher(request).inScenario(RECOVERY).whenScenarioStateIs(RECOVERED)
      .willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  // Answers every screening with the same answer, whichever Exchange asks.
  public void respondsToAnyExchangeWith(ScreeningDecisionResponse response) {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  // Answers every screening 200 with the Exchange ID that asked and no decision.
  public void respondsWithoutADecisionForAnyExchange() {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse()
      .withHeader("Content-Type", "application/json")
      .withBody("{\"exchangeId\":\"{{jsonPath request.body '$.exchangeId'}}\"}")
      .withTransformers("response-template")));
  }

  // Answers every screening with the status and an empty error body.
  public void failsForAnyExchange(int status) {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(status)
      .withHeader("Content-Type", "application/json").withBody("{}")));
  }

  // Decides for the Asset and address, whichever Exchange asks.
  public void respondsForAnyExchange(Asset asset, String address, Decision decision) {
    respondsForAnyExchange(asset, address, decision, Duration.ZERO);
  }

  // The same, answered after the delay.
  public void respondsForAnyExchange(Asset asset, String address, Decision decision, Duration delay) {
    server.stubFor(post(urlPathEqualTo(PATH))
      .withRequestBody(matchingJsonPath("$.asset", equalTo(asset.name())))
      .withRequestBody(matchingJsonPath("$.address", equalTo(address)))
      .withHeader("Authorization", absent())
      .willReturn(aResponse()
        .withHeader("Content-Type", "application/json")
        .withBody("{\"exchangeId\":\"{{jsonPath request.body '$.exchangeId'}}\",\"decision\":\"%s\"}"
          .formatted(decision))
        .withTransformers("response-template")
        .withFixedDelay((int) delay.toMillis())));
  }
}
