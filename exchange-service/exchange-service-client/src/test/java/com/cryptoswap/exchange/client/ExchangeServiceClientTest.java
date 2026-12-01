package com.cryptoswap.exchange.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.Network;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.Side;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// The client against a WireMock stand-in for exchange-service, at a base URL that carries a path.
class ExchangeServiceClientTest {

  private static final String BASE_PATH = "/exchange";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final CryptoAmountResponse HALF_BTC = new CryptoAmountResponse("0.5", Asset.BTC);
  private static final EstimateResponse ESTIMATE = new EstimateResponse(Asset.BTC, Asset.ETH, Side.SEND, HALF_BTC,
    new CryptoAmountResponse("9.93905", Asset.ETH), new CryptoAmountResponse("0.00010061", Asset.BTC),
    new CryptoAmountResponse("100", Asset.BTC));
  private static final ApiError BELOW_MINIMUM = new ApiError("CSW-EXC-0010", "BAD_REQUEST",
    "The amount to send is below the minimum of 0.00010061 BTC",
    new ApiError.Detail("https://errors.test/exchange/CSW-EXC-0010", Map.of()));

  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());

  private ExchangeServiceClient client;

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
  void shouldListTheAssetsAndPairs() {
    // given
    var assets = List.of(new AssetResponse(Asset.BTC, Network.BITCOIN, 8));
    var pairs = List.of(new PairResponse(Asset.BTC, Asset.ETH));
    SERVER
      .stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/assets")).willReturn(okJson(JSON.writeValueAsString(assets))));
    SERVER
      .stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/pairs")).willReturn(okJson(JSON.writeValueAsString(pairs))));

    // when / then
    assertThat(client.assets()).isEqualTo(assets);
    assertThat(client.pairs()).isEqualTo(pairs);
  }

  @Test
  void shouldAskForThePairsLimits() {
    // given
    var limits = new LimitsResponse(Asset.BTC, Asset.ETH, new CryptoAmountResponse("0.00010061", Asset.BTC),
      new CryptoAmountResponse("100", Asset.BTC));
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/limits"))
      .withQueryParam("send", equalTo("BTC")).withQueryParam("receive", equalTo("ETH"))
      .willReturn(okJson(JSON.writeValueAsString(limits))));

    // when
    var actual = client.limits(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(limits);
  }

  @Test
  void shouldAskForAnEstimateWithNoCredential() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .withQueryParam("send", equalTo("BTC")).withQueryParam("receive", equalTo("ETH"))
      .withQueryParam("side", equalTo("SEND")).withQueryParam("amount", equalTo("0.5"))
      .willReturn(okJson(JSON.writeValueAsString(ESTIMATE))));

    // when
    var actual = client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");

    // then
    assertThat(actual).isEqualTo(ESTIMATE);
    SERVER.verify(getRequestedFor(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .withHeader("Authorization", absent()));
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 500, 503})
  void shouldRaiseTheStatusAndTheErrorOfARefusal(int status) {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .willReturn(jsonResponse(JSON.writeValueAsString(BELOW_MINIMUM), status)));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.0001"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(status);
    assertThat(actual.error()).contains(BELOW_MINIMUM);
    assertThat(actual).hasMessage("exchange-service answered %d CSW-EXC-0010".formatted(status));
  }

  @Test
  void shouldKeepTheErrorOfAnAnswerThatAsksToRetryLater() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .willReturn(jsonResponse(JSON.writeValueAsString(BELOW_MINIMUM), 503).withHeader("Retry-After", "1")));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(503);
    assertThat(actual.error()).contains(BELOW_MINIMUM);
  }

  @Test
  void shouldRaiseARefusalWithNoErrorBody() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(502);
    assertThat(actual.error()).isEmpty();
    assertThat(actual).hasMessage("exchange-service answered 502");
  }

  @Test
  void shouldRaiseAnAnswerThatCannotBeRead() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates")).willReturn(okJson("not json")));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(200);
    assertThat(actual).hasMessage("exchange-service answered 200 with a body that cannot be read");
  }

  @Test
  void shouldRaiseNoAnswerWithStatusZero() {
    // given
    SERVER.stubFor(get(urlPathEqualTo(BASE_PATH + "/v1/guest/estimates"))
      .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> client.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.httpStatus()).isZero();
    assertThat(actual).hasMessage("exchange-service could not be reached");
  }

  // A guest query asks venue-service once, and venue-service-client reads for 13 s; the 503 or 500 a
  // slow venue-service causes must reach the caller before its own read timeout.
  @Test
  void shouldReadForLongerThanVenueServiceClient() {
    // then
    assertThat(ExchangeServiceClients.CONNECT_TIMEOUT).isEqualTo(Duration.ofSeconds(2));
    assertThat(ExchangeServiceClients.READ_TIMEOUT).isEqualTo(Duration.ofSeconds(15))
      .isGreaterThan(Duration.ofSeconds(13));
  }
}
