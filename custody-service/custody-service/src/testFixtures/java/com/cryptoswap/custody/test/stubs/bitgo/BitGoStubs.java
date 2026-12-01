package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoAddressResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoVerifyAddressResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

// BitGo Express as custody-service's test profile configures it (application-test.yml).
public class BitGoStubs {

  public static final String ACCESS_TOKEN = "test-bitgo-token";
  public static final String BTC_COIN = "btc";
  public static final String ETH_COIN = "eth";
  public static final String BTC_WALLET_ID = "0123456789abcdef0123456789abcdef";
  public static final String ETH_WALLET_ID = "fedcba9876543210fedcba9876543210";
  public static final CreateAddressCall BTC_ADDRESS_CALL = new CreateAddressCall(BTC_COIN, BTC_WALLET_ID);
  public static final CreateAddressCall ETH_ADDRESS_CALL = new CreateAddressCall(ETH_COIN, ETH_WALLET_ID);

  private final ObjectMapper objectMapper;
  private final WireMockServer server;
  private final CreateAddressStubDefinition createAddress;
  private final VerifyAddressStubDefinition verifyAddress;

  public BitGoStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
    this.createAddress = new CreateAddressStubDefinition(objectMapper, server);
    this.verifyAddress = new VerifyAddressStubDefinition(objectMapper, server);
  }

  public void stubCreateAddress(CreateAddressCall call, String address) {
    createAddress.respondsWith(call, new BitGoAddressResponse(address));
  }

  // Each call to the wallet answers the next address, as BitGo issues a new one each time.
  public void stubCreateAddresses(CreateAddressCall call, List<String> addresses) {
    var scenario = "addresses of " + call;
    for (int i = 0; i < addresses.size(); i++) {
      var state = i == 0 ? STARTED : "issued " + i;
      server.stubFor(createAddress.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willSetStateTo("issued " + (i + 1))
        .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(addresses.get(i))))));
    }
  }

  // A slow BitGo, so that concurrent requests overlap while it answers.
  public void stubCreateAddressAfter(CreateAddressCall call, String address, Duration delay) {
    server.stubFor(createAddress.requestMatcher(call)
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(address)))
        .withFixedDelay((int) delay.toMillis())));
  }

  // BitGo fails the first calls with the status, then issues the address.
  public void stubCreateAddressFailingThen(CreateAddressCall call, int failures, HttpStatus status, String address) {
    var scenario = "failing " + call;
    for (int i = 0; i < failures; i++) {
      var state = i == 0 ? STARTED : "failed " + i;
      server.stubFor(createAddress.requestMatcher(call)
        .inScenario(scenario)
        .whenScenarioStateIs(state)
        .willSetStateTo("failed " + (i + 1))
        .willReturn(aResponse().withStatus(status.value())));
    }
    server.stubFor(createAddress.requestMatcher(call)
      .inScenario(scenario)
      .whenScenarioStateIs(failures == 0 ? STARTED : "failed " + failures)
      .willReturn(okJson(objectMapper.writeValueAsString(new BitGoAddressResponse(address)))));
  }

  public void stubCreateAddress(CreateAddressCall call, HttpStatus status) {
    createAddress.respondsWith(call, status, Map.of("error", "wallet not found", "name", "Invalid"));
  }

  public void stubCreateAddressWithoutAddress(CreateAddressCall call) {
    server.stubFor(createAddress.requestMatcher(call).willReturn(okJson("{\"id\": \"x\"}")));
  }

  // A 2xx or 3xx answer whose body is not the answer BitGo documents.
  public void stubCreateAddressAnswering(CreateAddressCall call, HttpStatus status, String body) {
    server.stubFor(createAddress.requestMatcher(call)
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubVerifyAddressAnswering(String coin, String address, HttpStatus status, String body) {
    server.stubFor(verifyAddress.requestMatcher(new VerifyAddressCall(coin, address))
      .willReturn(
        aResponse().withStatus(status.value()).withHeader("Content-Type", "application/json").withBody(body)));
  }

  public void stubCreateAddressConnectionReset(CreateAddressCall call) {
    server
      .stubFor(createAddress.requestMatcher(call).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
  }

  public void stubVerifyAddress(String coin, String address, boolean valid) {
    verifyAddress.respondsWith(new VerifyAddressCall(coin, address), new BitGoVerifyAddressResponse(valid));
  }

  public void stubVerifyAddress(String coin, String address, HttpStatus status) {
    verifyAddress.respondsWith(new VerifyAddressCall(coin, address), status,
      Map.of("message", "upstream failure", "name", "Error"));
  }

  public void stubVerifyAddressWithoutAnswer(String coin, String address) {
    server.stubFor(verifyAddress.requestMatcher(new VerifyAddressCall(coin, address)).willReturn(okJson("{}")));
  }

  public int createAddressRequests(CreateAddressCall call) {
    return server.findAll(postRequestedFor(urlEqualTo(CreateAddressStubDefinition.path(call)))).size();
  }

  public int verifyAddressRequests(String coin) {
    return server.findAll(postRequestedFor(urlEqualTo(VerifyAddressStubDefinition.path(coin)))).size();
  }
}
