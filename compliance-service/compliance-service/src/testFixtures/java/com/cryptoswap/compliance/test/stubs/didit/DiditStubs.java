package com.cryptoswap.compliance.test.stubs.didit;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// Didit's wallet screening API on the shared WireMock server. Stubs match the request body and the
// API key, so a wrong request finds no stub and fails the test.
public class DiditStubs {

  public static final String API_KEY = "test-api-key";
  private static final String PATH = "/v3/wallet-screening/";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final WireMockServer server;

  public DiditStubs(WireMockServer server) {
    this.server = server;
  }

  public record WalletScreeningRequest(String walletAddress, String blockchain) {
  }

  public record WalletScreeningAnswer(String status, @Nullable Boolean sanctionsHit, @Nullable String severity) {

    public static WalletScreeningAnswer screened(boolean sanctionsHit, String severity) {
      return new WalletScreeningAnswer("SCREENED", sanctionsHit, severity);
    }
  }

  public void stubWalletScreening(WalletScreeningRequest request, WalletScreeningAnswer answer) {
    server.stubFor(matching(request).willReturn(aResponse()
      .withStatus(200)
      .withHeader("Content-Type", "application/json")
      .withBody(bodyOf(answer))));
  }

  public void stubWalletScreening(WalletScreeningRequest request, int httpStatus) {
    server.stubFor(matching(request).willReturn(aResponse()
      .withStatus(httpStatus)
      .withHeader("Content-Type", "application/json")
      .withBody("{\"detail\":\"stubbed error\"}")));
  }

  public void stubWalletScreeningBody(WalletScreeningRequest request, String body) {
    server.stubFor(matching(request).willReturn(aResponse()
      .withStatus(200)
      .withHeader("Content-Type", "application/json")
      .withBody(body)));
  }

  public void stubWalletScreeningDelayed(WalletScreeningRequest request, WalletScreeningAnswer answer,
    Duration delay) {
    server.stubFor(matching(request).willReturn(aResponse()
      .withStatus(200)
      .withHeader("Content-Type", "application/json")
      .withBody(bodyOf(answer))
      .withFixedDelay((int) delay.toMillis())));
  }

  public void verifyWalletScreeningCalls(int count, WalletScreeningRequest request) {
    server.verify(count, requested(request));
  }

  public void verifyNoWalletScreeningCalls() {
    server.verify(0, postRequestedFor(urlEqualTo(PATH)));
  }

  private static MappingBuilder matching(WalletScreeningRequest request) {
    return post(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(API_KEY))
      .withRequestBody(equalToJson(bodyOf(request)));
  }

  private static RequestPatternBuilder requested(WalletScreeningRequest request) {
    return postRequestedFor(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(API_KEY))
      .withRequestBody(equalToJson(bodyOf(request)));
  }

  private static String bodyOf(WalletScreeningRequest request) {
    return JSON.writeValueAsString(Map.of("wallet_address", request.walletAddress(),
      "blockchain", request.blockchain()));
  }

  private static String bodyOf(WalletScreeningAnswer answer) {
    var body = new LinkedHashMap<String, @Nullable Object>();
    body.put("provider", "merklescience");
    body.put("screening_type", "WALLET_SCREENING");
    body.put("risk_score", 95);
    body.put("status", answer.status());
    body.put("sanctions_hit", answer.sanctionsHit());
    body.put("severity", answer.severity());
    body.put("raw_response", Map.of());
    return JSON.writeValueAsString(body);
  }
}
