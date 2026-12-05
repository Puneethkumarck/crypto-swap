package com.cryptoswap.exchange.client;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.APPROVAL_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_APPROVAL_KEY;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_CLIENT_IP;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BELOW_MINIMUM_ERROR;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.PAIRS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.VENUE_UNAVAILABLE_ERROR;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.GuestFixtures;
import com.cryptoswap.exchange.api.model.Side;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// The client against a WireMock stand-in for exchange-service, at a base URL that carries a path.
// No Spring context is started, so the server is this class's own (ADR-0016 shares one across
// cached contexts).
class ExchangeServiceClientTest {

  private static final String BASE_PATH = "/exchange";
  private static final String ESTIMATES = BASE_PATH + "/v1/guest/estimates";
  private static final String EXCHANGES = BASE_PATH + "/v1/guest/exchanges";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final Instant DEPOSIT_DEADLINE = Instant.parse("2026-12-03T10:15:30.123456Z");
  private static final ApiError SERVICE_UNAVAILABLE_ERROR = GuestFixtures.apiError("CSW-EXC-0020",
    "Service Unavailable", "Service Unavailable");
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());

  private ExchangeServiceClient client;

  // What an ExchangeServiceException carries.
  private record Failure(int httpStatus, Optional<ApiError> error, String message) {

    static Failure of(ExchangeServiceException exception) {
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
  void setUp() {
    SERVER.resetAll();
    client = ExchangeServiceClients.create(SERVER.baseUrl() + BASE_PATH + "/");
  }

  @Test
  void shouldListTheAssets() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/assets"))
      .willReturn(okJson(JSON.writeValueAsString(ASSETS_RESPONSE))));

    // when
    var actual = client.assets();

    // then
    assertThat(actual).isEqualTo(ASSETS_RESPONSE);
  }

  @Test
  void shouldListThePairs() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/pairs"))
      .willReturn(okJson(JSON.writeValueAsString(PAIRS_RESPONSE))));

    // when
    var actual = client.pairs();

    // then
    assertThat(actual).isEqualTo(PAIRS_RESPONSE);
  }

  @Test
  void shouldAskForThePairsLimits() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/limits"))
      .withQueryParam("send", equalTo("BTC")).withQueryParam("receive", equalTo("ETH"))
      .willReturn(okJson(JSON.writeValueAsString(BTC_ETH_LIMITS_RESPONSE))));

    // when
    var actual = client.limits(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldAskForAnEstimateWithNoCredential() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES))
      .withQueryParam("send", equalTo("BTC")).withQueryParam("receive", equalTo("ETH"))
      .withQueryParam("side", equalTo("SEND")).withQueryParam("amount", equalTo("0.5"))
      .withHeader("Authorization", absent())
      .willReturn(okJson(JSON.writeValueAsString(BTC_ETH_SEND_ESTIMATE_RESPONSE))));

    // when
    var actual = client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
    SERVER.verify(1, getRequestedFor(urlPathEqualTo(ESTIMATES)).withHeader("Authorization", absent()));
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 500, 503})
  void shouldRaiseTheStatusAndTheErrorOfARefusal(int status) {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES))
      .willReturn(jsonResponse(JSON.writeValueAsString(BELOW_MINIMUM_ERROR), status)));
    var expected = new Failure(status, Optional.of(BELOW_MINIMUM_ERROR),
      "exchange-service answered %d CSW-EXC-0010".formatted(status));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.0001"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldKeepTheErrorOfAnAnswerThatAsksToRetryLater() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES))
      .willReturn(jsonResponse(JSON.writeValueAsString(BELOW_MINIMUM_ERROR), 503).withHeader("Retry-After", "1")));
    var expected = new Failure(503, Optional.of(BELOW_MINIMUM_ERROR), "exchange-service answered 503 CSW-EXC-0010");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRaiseARefusalWithNoErrorBody() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES)).willReturn(aResponse().withStatus(502).withBody("Bad gateway")));
    var expected = new Failure(502, Optional.empty(), "exchange-service answered 502");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRaiseAnAnswerThatCannotBeRead() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES)).willReturn(okJson("not json")));
    var expected = new Failure(200, Optional.empty(), "exchange-service answered 200 with a body that cannot be read");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRaiseNoAnswerWithStatusZero() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
    var expected = new Failure(0, Optional.empty(), "exchange-service could not be reached");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  // Headers that came, then a body that broke off: Feign gives the failure the 200 status of the
  // headers, but exchange-service gave no answer, as for a connection reset before them.
  @Test
  void shouldRaiseAnAnswerWhoseBodyBreaksOffAsNoAnswer() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES)).willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK)));
    var expected = new Failure(0, Optional.empty(), "exchange-service could not be reached");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRaiseTheVenueUnavailableAnswerAsItsOwnException() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES))
      .willReturn(jsonResponse(JSON.writeValueAsString(VENUE_UNAVAILABLE_ERROR), 503)));

    // when
    var actual = catchThrowableOfType(VenueUnavailableException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.error()).isEqualTo(VENUE_UNAVAILABLE_ERROR);
  }

  // A 503 without the Venue-unavailable code, such as a proxy's, is not one the client knows to retry.
  @Test
  void shouldRaiseAnotherServiceUnavailableAnswerAsARefusal() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES)).willReturn(aResponse().withStatus(503).withBody("Unavailable")));
    var expected = new Failure(503, Optional.empty(), "exchange-service answered 503");

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Failure.of(actual)).isEqualTo(expected);
  }

  // venue-service-client connects within 2 s and reads within 13 s, so exchange-service has its answer
  // by 15 s; the client still reads an answer that takes a little longer, with room for a slow runner.
  @Test
  void shouldWaitLongerThanVenueServiceClientCanTake() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(ESTIMATES))
      .willReturn(okJson(JSON.writeValueAsString(BTC_ETH_SEND_ESTIMATE_RESPONSE)).withFixedDelay(15_200)));

    // when
    var actual = client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
  }

  @Test
  void shouldCreateAnExchangeWithTheKeyTheClientAddressAndTheRequestAsJson() {
    // given
    var created = exchangeResponse(EXCHANGE_ID, DEPOSIT_DEADLINE);
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES))
      .withHeader("Idempotency-Key", equalTo(SOME_IDEMPOTENCY_KEY))
      .withHeader("X-Client-IP", equalTo(SOME_CLIENT_IP))
      .withHeader("Content-Type", containing("application/json"))
      .withHeader("Authorization", absent())
      .withRequestBody(equalToJson(JSON.writeValueAsString(CREATE_EXCHANGE_REQUEST)))
      .willReturn(jsonResponse(JSON.writeValueAsString(created), 201)));

    // when
    var actual = client.createExchange(SOME_IDEMPOTENCY_KEY, SOME_CLIENT_IP, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(created);
  }

  @Test
  void shouldReadAnExchangeByItsExchangeId() {
    // given
    var exchange = exchangeResponse(EXCHANGE_ID, DEPOSIT_DEADLINE);
    SERVER.stubFor(get(urlPathEqualTo(EXCHANGES + "/" + EXCHANGE_ID))
      .willReturn(okJson(JSON.writeValueAsString(exchange))));

    // when
    var actual = client.exchange(EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(exchange);
  }

  @Test
  void shouldGiveTheRefundAddressWithTheKeyAndTheRequestAsJson() {
    // given
    var exchange = exchangeResponse(EXCHANGE_ID, DEPOSIT_DEADLINE);
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES + "/" + EXCHANGE_ID + "/refund-address"))
      .withHeader("Idempotency-Key", equalTo(SOME_REFUND_ADDRESS_KEY))
      .withHeader("Content-Type", containing("application/json"))
      .withHeader("Authorization", absent())
      .withRequestBody(equalToJson(JSON.writeValueAsString(REFUND_ADDRESS_REQUEST)))
      .willReturn(okJson(JSON.writeValueAsString(exchange))));

    // when
    var actual = client.giveRefundAddress(EXCHANGE_ID, SOME_REFUND_ADDRESS_KEY, REFUND_ADDRESS_REQUEST);

    // then
    assertThat(actual).isEqualTo(exchange);
  }

  @Test
  void shouldAnswerTheApprovalWithTheKeyAndTheRequestAsJson() {
    // given
    var exchange = exchangeResponse(EXCHANGE_ID, DEPOSIT_DEADLINE);
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES + "/" + EXCHANGE_ID + "/approval"))
      .withHeader("Idempotency-Key", equalTo(SOME_APPROVAL_KEY))
      .withHeader("Content-Type", containing("application/json"))
      .withHeader("Authorization", absent())
      .withRequestBody(equalToJson(JSON.writeValueAsString(APPROVAL_REQUEST)))
      .willReturn(okJson(JSON.writeValueAsString(exchange))));

    // when
    var actual = client.answerApproval(EXCHANGE_ID, SOME_APPROVAL_KEY, APPROVAL_REQUEST);

    // then
    assertThat(actual).isEqualTo(exchange);
  }

  @Test
  void shouldRaiseTheStatusAndTheErrorOfAnAnswerNotWanted() {
    // given
    var refused = GuestFixtures.apiError("CSW-EXC-0032", "Conflict",
      "Exchange %s waits for no answer to a new Estimate".formatted(EXCHANGE_ID));
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES + "/" + EXCHANGE_ID + "/approval"))
      .willReturn(jsonResponse(JSON.writeValueAsString(refused), 409)));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.answerApproval(EXCHANGE_ID, SOME_APPROVAL_KEY, APPROVAL_REQUEST));

    // then
    assertThat(Failure.of(actual)).isEqualTo(new Failure(409, Optional.of(refused),
      "exchange-service answered 409 CSW-EXC-0032"));
  }

  @Test
  void shouldRaiseTheStatusAndTheErrorOfARefusedRefundAddress() {
    // given
    var refused = GuestFixtures.apiError("CSW-EXC-0030", "Forbidden",
      "The action secret does not allow acting on Exchange %s".formatted(EXCHANGE_ID));
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES + "/" + EXCHANGE_ID + "/refund-address"))
      .willReturn(jsonResponse(JSON.writeValueAsString(refused), 403)));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.giveRefundAddress(EXCHANGE_ID, SOME_REFUND_ADDRESS_KEY, REFUND_ADDRESS_REQUEST));

    // then
    assertThat(Failure.of(actual)).isEqualTo(new Failure(403, Optional.of(refused),
      "exchange-service answered 403 CSW-EXC-0030"));
  }

  @Test
  void shouldRaiseTheServiceUnavailableAnswerAsItsOwnException() {
    // given
    SERVER.stubFor(post(urlPathEqualTo(EXCHANGES))
      .willReturn(jsonResponse(JSON.writeValueAsString(SERVICE_UNAVAILABLE_ERROR), 503)));

    // when
    var actual = catchThrowableOfType(ServiceUnavailableException.class,
      () -> client.createExchange(SOME_IDEMPOTENCY_KEY, SOME_CLIENT_IP, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(actual.error()).isEqualTo(SERVICE_UNAVAILABLE_ERROR);
  }
}
