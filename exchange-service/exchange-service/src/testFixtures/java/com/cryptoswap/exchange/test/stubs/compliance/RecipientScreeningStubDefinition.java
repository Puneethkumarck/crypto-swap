package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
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

public class RecipientScreeningStubDefinition
  extends
    StubDefinition<RecipientAddressScreeningRequest, ScreeningDecisionResponse> {

  private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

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

  public void failsOnceThenRespondsWith(RecipientAddressScreeningRequest request, int status,
    ScreeningDecisionResponse response) {
    server.stubFor(requestMatcher(request).inScenario(RECOVERY).whenScenarioStateIs(Scenario.STARTED)
      .willReturn(aResponse().withStatus(status))
      .willSetStateTo(RECOVERED));
    server.stubFor(requestMatcher(request).inScenario(RECOVERY).whenScenarioStateIs(RECOVERED)
      .willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  public void respondsToAnyExchangeWith(ScreeningDecisionResponse response) {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  public void respondsWithoutADecisionForAnyExchange() {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse()
      .withHeader("Content-Type", "application/json")
      .withBody("{\"exchangeId\":\"{{jsonPath request.body '$.exchangeId'}}\"}")
      .withTransformers("response-template")));
  }

  public void failsForAnyExchange(int status) {
    server.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(status)
      .withHeader("Content-Type", "application/json").withBody("{}")));
  }

  public void respondsForAnyExchange(Asset asset, String address, Decision decision) {
    respondsForAnyExchange(asset, address, decision, Duration.ZERO);
  }

  public void respondsForAnyExchange(Asset asset, String address, Decision decision, Duration delay) {
    server.stubFor(post(urlPathEqualTo(PATH))
      .withRequestBody(matchingJsonPath("$.exchangeId", matching(UUID_PATTERN)))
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

  public void respondsForAnyUnassignedDeposit(Asset asset, String address, Decision decision) {
    server.stubFor(post(urlPathEqualTo(PATH))
      .withRequestBody(matchingJsonPath("$.unassignedDepositId", matching(UUID_PATTERN)))
      .withRequestBody(matchingJsonPath("$.asset", equalTo(asset.name())))
      .withRequestBody(matchingJsonPath("$.address", equalTo(address)))
      .withHeader("Authorization", absent())
      .willReturn(aResponse()
        .withHeader("Content-Type", "application/json")
        .withBody("{\"unassignedDepositId\":\"{{jsonPath request.body '$.unassignedDepositId'}}\",\"decision\":\"%s\"}"
          .formatted(decision))
        .withTransformers("response-template")));
  }
}
