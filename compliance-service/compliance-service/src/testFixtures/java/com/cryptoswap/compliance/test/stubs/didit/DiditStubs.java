package com.cryptoswap.compliance.test.stubs.didit;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

// Didit's wallet screening API on the shared WireMock server.
public class DiditStubs {

  public static final String API_KEY = "test-api-key";

  private final WireMockServer server;
  private final WalletScreeningStubDefinition walletScreening;

  public DiditStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.walletScreening = new WalletScreeningStubDefinition(objectMapper, server);
  }

  public record WalletScreeningRequest(@JsonProperty("wallet_address") String walletAddress, String blockchain) {
  }

  // Didit's answer, with the fields the adapter ignores filled in as Didit sends them.
  public record WalletScreeningAnswer(
    String provider,
    @JsonProperty("screening_type") String screeningType,
    @JsonProperty("risk_score") int riskScore,
    @Nullable String status,
    @JsonProperty("sanctions_hit") @Nullable Boolean sanctionsHit,
    @Nullable String severity,
    @JsonProperty("raw_response") Map<String, Object> rawResponse) {

    public static WalletScreeningAnswer screened(boolean sanctionsHit, String severity) {
      return answer("SCREENED", sanctionsHit, severity);
    }

    public static WalletScreeningAnswer answer(@Nullable String status, @Nullable Boolean sanctionsHit,
      @Nullable String severity) {
      return new WalletScreeningAnswer("merklescience", "WALLET_SCREENING", 95, status, sanctionsHit, severity,
        Map.of());
    }
  }

  public void stubWalletScreening(WalletScreeningRequest request, WalletScreeningAnswer answer) {
    walletScreening.respondsWith(request, answer);
  }

  public void stubWalletScreening(WalletScreeningRequest request, HttpStatus status) {
    walletScreening.respondsWith(request, status, Map.of("detail", "stubbed error"));
  }

  public void stubWalletScreeningBody(WalletScreeningRequest request, String body) {
    walletScreening.respondsWithBody(request, body);
  }

  public void stubWalletScreeningDelayed(WalletScreeningRequest request, WalletScreeningAnswer answer,
    Duration delay) {
    walletScreening.respondsLate(request, answer, delay);
  }

  public void stubWalletScreeningFault(WalletScreeningRequest request, Fault fault) {
    walletScreening.respondsWithFault(request, fault);
  }

  public void verifyWalletScreeningCalls(int count, WalletScreeningRequest request) {
    walletScreening.verifyCalls(count, request);
  }

  public void verifyNoWalletScreeningCalls() {
    server.verify(0, postRequestedFor(urlEqualTo(WalletScreeningStubDefinition.PATH)));
  }
}
