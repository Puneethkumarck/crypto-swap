package com.cryptoswap.compliance.test.stubs.didit;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

// Didit's wallet screening and transaction APIs on the shared WireMock server.
public class DiditStubs {

  public static final String API_KEY = "test-api-key";

  private final WireMockServer server;
  private final WalletScreeningStubDefinition walletScreening;
  private final TransactionScreeningStubDefinition transactionScreening;

  public DiditStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.walletScreening = new WalletScreeningStubDefinition(objectMapper, server);
    this.transactionScreening = new TransactionScreeningStubDefinition(objectMapper, server);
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

  // What the adapter sends for a deposit: the amount as a plain decimal string, the coin, its chain.
  public record TransactionScreeningRequest(String exchangeId, String depositAddress, String transactionHash,
    String amount, String currency, String chain) {
  }

  // Didit's answer to a created transaction, with the fields the adapter ignores filled in as Didit sends them.
  public record TransactionScreeningAnswer(
    String uuid,
    @JsonProperty("txn_id") String txnId,
    @Nullable String status,
    int score,
    @Nullable String severity,
    @JsonProperty("provider_results") @Nullable List<ProviderResult> providerResults) {

    public static TransactionScreeningAnswer screened(String status, String severity) {
      return answer(status, List.of(ProviderResult.transactionScreening("COMPLETED", severity)));
    }

    public static TransactionScreeningAnswer answer(@Nullable String status,
      @Nullable List<ProviderResult> providerResults) {
      return new TransactionScreeningAnswer("abcdef12-3456-4890-abcd-ef1234567890", "stub", status, 40, "MEDIUM",
        providerResults);
    }
  }

  public record ProviderResult(
    String provider,
    @JsonProperty("result_type") @Nullable String resultType,
    @Nullable String status,
    @Nullable String severity,
    int score,
    Map<String, Object> payload) {

    public static ProviderResult transactionScreening(@Nullable String status, @Nullable String severity) {
      return of("TRANSACTION_SCREENING", status, severity);
    }

    public static ProviderResult of(@Nullable String resultType, @Nullable String status,
      @Nullable String severity) {
      return new ProviderResult("merklescience", resultType, status, severity, 77, Map.of("risk", "raw"));
    }
  }

  public void stubTransactionScreening(TransactionScreeningRequest request, TransactionScreeningAnswer answer) {
    transactionScreening.respondsWith(request, answer);
  }

  public void stubTransactionScreening(TransactionScreeningRequest request, HttpStatus status) {
    transactionScreening.respondsWith(request, status, Map.of("detail", "stubbed error"));
  }

  public void stubTransactionScreeningBody(TransactionScreeningRequest request, String body) {
    transactionScreening.respondsWithBody(request, body);
  }

  public void stubTransactionScreeningDelayed(TransactionScreeningRequest request,
    TransactionScreeningAnswer answer, Duration delay) {
    transactionScreening.respondsLate(request, answer, delay);
  }

  public void stubTransactionScreeningFault(TransactionScreeningRequest request, Fault fault) {
    transactionScreening.respondsWithFault(request, fault);
  }

  public void verifyTransactionScreeningCalls(int count, TransactionScreeningRequest request) {
    transactionScreening.verifyCalls(count, request);
  }

  public void verifyNoTransactionScreeningCalls() {
    server.verify(0, postRequestedFor(urlEqualTo(TransactionScreeningStubDefinition.PATH)));
  }
}
