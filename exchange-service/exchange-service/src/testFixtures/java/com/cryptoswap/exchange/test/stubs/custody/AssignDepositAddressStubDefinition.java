package com.cryptoswap.exchange.test.stubs.custody;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// PUT /internal/v1/exchanges/{exchangeId}/deposit-address, matched on the Exchange ID and the Asset,
// with no credential (ADR-0017). A creation makes its Exchange ID at random, so a stub can also answer
// for any Exchange ID, echoing it back as custody-service does.
public class AssignDepositAddressStubDefinition
  extends
    StubDefinition<DepositAddressAssignment, DepositAddressResponse> {

  private static final String ANY_EXCHANGE_PATH = "/internal/v1/exchanges/[^/]+/deposit-address";
  private static final Pattern EXCHANGE_ID_IN_PATH = Pattern.compile("/internal/v1/exchanges/([^/]+)/deposit-address");
  private static final String RETRY_SCENARIO = "assignment answered on the second try";
  private static final String FAILED_ONCE = "failed once";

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

  // Assigns the address to whatever Exchange ID asks for the Asset.
  public void respondsForAnyExchange(AssetCode asset, String address) {
    server.stubFor(anyExchange(asset).willReturn(echoingTheExchangeId(asset, address)));
  }

  // Answers every assignment for the Asset with the status and an empty error body.
  public void failsForAnyExchange(AssetCode asset, int status) {
    server.stubFor(anyExchange(asset).willReturn(aResponse().withStatus(status)
      .withHeader("Content-Type", "application/json").withBody("{}")));
  }

  // Answers every assignment for the Asset as custody-service does when the pool is empty: 409 CSW-CUS-0002 (#46).
  public void poolEmptyForAnyExchange(AssetCode asset) {
    server.stubFor(anyExchange(asset).willReturn(poolEmpty(asset)));
  }

  // Answers the first assignment for the Asset with an empty pool, then assigns the address.
  public void poolEmptyForAnyExchangeOnTheFirstTry(AssetCode asset, String address) {
    server.stubFor(anyExchange(asset).inScenario(RETRY_SCENARIO).whenScenarioStateIs(Scenario.STARTED)
      .willSetStateTo(FAILED_ONCE).willReturn(poolEmpty(asset)));
    server.stubFor(anyExchange(asset).inScenario(RETRY_SCENARIO).whenScenarioStateIs(FAILED_ONCE)
      .willReturn(echoingTheExchangeId(asset, address)));
  }

  // Answers 500 to the first assignment for the Asset, then assigns the address.
  public void respondsForAnyExchangeOnTheSecondTry(AssetCode asset, String address) {
    server.stubFor(anyExchange(asset).inScenario(RETRY_SCENARIO).whenScenarioStateIs(Scenario.STARTED)
      .willSetStateTo(FAILED_ONCE)
      .willReturn(aResponse().withStatus(500).withHeader("Content-Type", "application/json").withBody("{}")));
    server.stubFor(anyExchange(asset).inScenario(RETRY_SCENARIO).whenScenarioStateIs(FAILED_ONCE)
      .willReturn(echoingTheExchangeId(asset, address)));
  }

  private static ResponseDefinitionBuilder poolEmpty(AssetCode asset) {
    return aResponse().withStatus(409).withHeader("Content-Type", "application/json")
      .withBody(("{\"code\": \"CSW-CUS-0002\", \"status\": \"Conflict\", "
        + "\"message\": \"No free Deposit Address for %s\"}").formatted(asset));
  }

  // The Exchange IDs assignments were asked for, in the order they were asked.
  public List<UUID> exchangeIdsAsked() {
    return server.findAll(putRequestedFor(urlPathMatching(ANY_EXCHANGE_PATH))).stream()
      .map(request -> EXCHANGE_ID_IN_PATH.matcher(request.getUrl()))
      .filter(Matcher::find)
      .map(matcher -> UUID.fromString(matcher.group(1)))
      .toList();
  }

  private MappingBuilder anyExchange(AssetCode asset) {
    return put(urlPathMatching(ANY_EXCHANGE_PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(new AssignDepositAddressRequest(asset))))
      .withHeader("Authorization", absent());
  }

  private static ResponseDefinitionBuilder echoingTheExchangeId(AssetCode asset, String address) {
    return aResponse()
      .withHeader("Content-Type", "application/json")
      .withBody("{\"exchangeId\":\"{{request.pathSegments.[3]}}\",\"asset\":\"%s\",\"address\":\"%s\"}"
        .formatted(asset, address))
      .withTransformers("response-template");
  }
}
