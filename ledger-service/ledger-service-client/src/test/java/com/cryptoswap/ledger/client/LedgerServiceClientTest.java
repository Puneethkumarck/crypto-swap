package com.cryptoswap.ledger.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.ApiError;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.api.model.PostingResponse;
import com.cryptoswap.ledger.api.model.Side;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// The client a service gets from the auto-configuration, against ledger-service on WireMock.
class LedgerServiceClientTest {

  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());
  private static final UUID EXCHANGE_ID = UUID.fromString("0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31");
  private static final UUID POSTING_ID = UUID.fromString("1c7e3f2a-6b8d-4f4c-8a21-8d3b5e9f7c42");
  private static final String BALANCES_PATH = "/internal/v1/balances";
  private static final String POSTINGS_PATH = "/internal/v1/exchanges/" + EXCHANGE_ID + "/postings";
  private static final String BALANCES_BODY = """
    [{"account": "CUSTODY", "asset": "BTC", "balance": 0.50000000}]
    """;
  private static final String POSTINGS_BODY = """
    {"items": [{"postingId": "%s", "exchangeId": "%s", "reference": "deposit", "description": "Deposit received",
      "postedAt": "2026-12-01T10:15:30.123456Z", "entries": [
        {"account": "CUSTODY", "side": "DEBIT", "asset": "BTC", "amount": 0.50000000},
        {"account": "OWED_TO_GUESTS", "side": "CREDIT", "asset": "BTC", "amount": 0.50000000}]}],
     "page": 1, "size": 5, "totalItems": 6}
    """.formatted(POSTING_ID, EXCHANGE_ID);

  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(LedgerServiceClientAutoConfiguration.class));

  private record Failure(int httpStatus, Optional<ApiError> error, String message) {

    static Failure of(LedgerServiceException exception) {
      return new Failure(exception.httpStatus(), exception.error(), String.valueOf(exception.getMessage()));
    }
  }

  @BeforeAll
  static void startServer() {
    SERVER.start();
  }

  @AfterAll
  static void stopServer() {
    SERVER.stop();
  }

  @BeforeEach
  void resetServer() {
    SERVER.resetAll();
  }

  @Test
  void shouldReadBalancesWithoutSendingACredential() {
    // given
    SERVER
      .stubFor(get(urlEqualTo(BALANCES_PATH)).withHeader("Authorization", absent()).willReturn(okJson(BALANCES_BODY)));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> client.findBalances(null, null));

    // then
    assertThat(actual).containsExactly(
      new AccountBalanceResponse(Account.CUSTODY, Asset.BTC, new BigDecimal("0.50000000")));
  }

  @Test
  void shouldNarrowBalancesByAccountAndAsset() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BALANCES_PATH))
      .withQueryParam("account", equalTo("VENUE"))
      .withQueryParam("asset", equalTo("ETH"))
      .willReturn(okJson("[]")));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> client.findBalances(Account.VENUE, Asset.ETH));

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldReadAPageOfPostings() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(POSTINGS_PATH))
      .withHeader("Authorization", absent())
      .withQueryParam("page", equalTo("1"))
      .withQueryParam("size", equalTo("5"))
      .willReturn(okJson(POSTINGS_BODY)));
    var expected = new PostingPageResponse(List.of(new PostingResponse(POSTING_ID, EXCHANGE_ID, "deposit",
      "Deposit received", Instant.parse("2026-12-01T10:15:30.123456Z"), List.of(
        new PostingEntry(Account.CUSTODY, Side.DEBIT, Asset.BTC, new BigDecimal("0.50000000")),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.CREDIT, Asset.BTC, new BigDecimal("0.50000000"))))),
      1, 5, 6);

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(),
      client -> client.findPostingsOfExchange(EXCHANGE_ID, 1, 5));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldKeepThePathPrefixOfTheBaseUrl() {
    // given
    SERVER.stubFor(get(urlEqualTo("/ledger" + BALANCES_PATH)).willReturn(okJson(BALANCES_BODY)));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl() + "/ledger/", client -> client.findBalances(null, null));

    // then
    assertThat(actual).hasSize(1);
  }

  @Test
  void shouldThrowTheApiErrorOfARefusedCall() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(POSTINGS_PATH)).willReturn(aResponse().withStatus(400)
      .withHeader("Content-Type", "application/json")
      .withBody(
        """
          {"code": "CSW-LED-0001", "status": "BAD_REQUEST", "message": "The request is invalid",
           "details": {"documentLink": "https://errors.test/CSW-LED-0001", "errors": {"size": ["must be less than or equal to 100"]}}}
          """)));
    var expected = new Failure(400, Optional.of(new ApiError("CSW-LED-0001", "BAD_REQUEST", "The request is invalid",
      new ApiError.Detail("https://errors.test/CSW-LED-0001", Map.of("size",
        List.of("must be less than or equal to 100"))))),
      "ledger-service answered 400 CSW-LED-0001");

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> Failure.of(catchThrowableOfType(
      LedgerServiceException.class, () -> client.findPostingsOfExchange(EXCHANGE_ID, 0, 101))));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  // Feign makes an answer with Retry-After a RetryableException; it is still an answer, not an unreachable service.
  @Test
  void shouldThrowTheApiErrorOfAnAnswerWithRetryAfter() {
    // given
    SERVER.stubFor(get(urlEqualTo(BALANCES_PATH)).willReturn(aResponse().withStatus(503)
      .withHeader("Content-Type", "application/json")
      .withHeader("Retry-After", "5")
      .withBody("""
        {"code": "CSW-LED-0500", "status": "SERVICE_UNAVAILABLE", "message": "Service Unavailable",
         "details": {"documentLink": "https://errors.test/CSW-LED-0500", "errors": {}}}
        """)));
    var expected = new Failure(503, Optional.of(new ApiError("CSW-LED-0500", "SERVICE_UNAVAILABLE",
      "Service Unavailable", new ApiError.Detail("https://errors.test/CSW-LED-0500",
        Map.<String, List<String>>of()))),
      "ledger-service answered 503 CSW-LED-0500");

    // when
    var actual = balancesFailureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldThrowWithoutAnApiErrorWhenTheBodyIsNotOne() {
    // given
    SERVER.stubFor(get(urlEqualTo(BALANCES_PATH)).willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

    // when
    var actual = balancesFailureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(502, Optional.empty(), "ledger-service answered 502"));
  }

  @Test
  void shouldThrowWhenASuccessfulAnswerCannotBeRead() {
    // given
    SERVER.stubFor(get(urlEqualTo(BALANCES_PATH)).willReturn(okJson("<html>Proxy</html>")));

    // when
    var actual = balancesFailureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(200, Optional.empty(), "ledger-service answered 200 with a body that cannot be read"));
  }

  @Test
  void shouldThrowWhenTheServiceCannotBeReached() {
    // given
    var stopped = new WireMockServer(wireMockConfig().dynamicPort());
    stopped.start();
    var unreachableUrl = stopped.baseUrl();
    stopped.stop();

    // when
    var actual = balancesFailureWith(unreachableUrl);

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(0, Optional.empty(), "ledger-service could not be reached"));
  }

  @Test
  void shouldGiveNoClientWithoutABaseUrl() {
    // when
    var actual = new AtomicReference<Map<String, LedgerServiceClient>>();
    contextRunner.run(context -> actual.set(context.getBeansOfType(LedgerServiceClient.class)));

    // then
    assertThat(actual.get()).isEmpty();
  }

  private Failure balancesFailureWith(String baseUrl) {
    return withClient(contextRunner, baseUrl, client -> Failure.of(catchThrowableOfType(
      LedgerServiceException.class, () -> client.findBalances(null, null))));
  }

  private static <T> T withClient(ApplicationContextRunner runner, String baseUrl,
    Function<LedgerServiceClient, T> call) {
    var result = new AtomicReference<T>();
    runner.withPropertyValues("application.clients.ledger.url=" + baseUrl)
      .run(context -> result.set(call.apply(context.getBean(LedgerServiceClient.class))));
    return result.get();
  }

  private static ResponseDefinitionBuilder okJson(String body) {
    return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
  }
}
