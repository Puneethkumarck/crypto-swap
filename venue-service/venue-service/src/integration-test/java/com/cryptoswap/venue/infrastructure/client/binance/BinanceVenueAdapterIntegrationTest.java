package com.cryptoswap.venue.infrastructure.client.binance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.Venue;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.CoinConfigResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.NetworkResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TickerPriceResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

// The adapter as the service wires it: its Feign client, request signing, timeouts and retries.
// The test profile reads with a 1 s timeout.
class BinanceVenueAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String SECRET_KEY = "test-secret-key";
  private static final Pair BTC_USDT = new Pair(Asset.BTC, Asset.USDT);

  private final WireMockServer server = WireMockHolder.server();
  private final BinanceStubs stubs;
  private final Venue adapter;

  enum Endpoint {

    TICKER_PRICE, EXCHANGE_INFO, TRADE_FEE;

    StubDefinition<?, ?> of(BinanceStubs stubs) {
      return switch (this) {
        case TICKER_PRICE -> stubs.tickerPrice();
        case EXCHANGE_INFO -> stubs.exchangeInfo();
        case TRADE_FEE -> stubs.tradeFee();
      };
    }
  }

  @Autowired
  BinanceVenueAdapterIntegrationTest(ObjectMapper objectMapper, Venue adapter) {
    super(objectMapper);
    this.stubs = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.adapter = adapter;
  }

  @Test
  void shouldReadTheMarketThatListsThePair() {
    // given
    stubs.stubEveryMarket();
    var expected = new VenueMarket(Asset.BTC, Asset.USDT, true, new BigDecimal("50000.00000000"),
      new BigDecimal("0.00001000"), new BigDecimal("9000.00000000"), new BigDecimal("5.00000000"),
      new BigDecimal("9000000.00000000"), new BigDecimal("0.001"));

    // when
    var actual = adapter.market(BTC_USDT);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadTheSameMarketForThePairTheOtherWayRound() {
    // given
    stubs.stubEveryMarket();
    var expected = adapter.market(BTC_USDT);

    // when
    var actual = adapter.market(new Pair(Asset.USDT, Asset.BTC));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldFindAMarketForEveryPair() {
    // given
    stubs.stubEveryMarket();
    var expected = Pair.all().stream().map(pair -> Map.entry(pair, true)).toList();

    // when
    var actual = Pair.all().stream()
      .map(pair -> Map.entry(pair, List.of(adapter.market(pair).base(), adapter.market(pair).quote())
        .containsAll(List.of(pair.send(), pair.receive()))))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReportAMarketThatIsNotTrading() {
    // given
    stubs.stubMarket(BinanceStubs.BTC_USDT, "HALT");

    // when
    var market = adapter.market(BTC_USDT);

    // then
    assertThat(market.trading()).isFalse();
  }

  @Test
  void shouldSendTheSignedRequestsWithoutTheSecret() {
    // given
    stubs.stubEveryMarket();

    // when
    adapter.market(new Pair(Asset.ETH, Asset.BTC));

    // then
    server.verify(getRequestedFor(urlPathEqualTo(stubs.tickerPrice().path())).withoutHeader("X-MBX-APIKEY"));
    assertThat(server.getAllServeEvents()).hasSize(3).allSatisfy(event -> {
      assertThat(event.getRequest().getUrl()).doesNotContain(SECRET_KEY);
      assertThat(event.getRequest().getHeaders().all())
        .allSatisfy(header -> assertThat(header.values()).doesNotContain(SECRET_KEY));
    });
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldReadTheWithdrawalFeeOfEachAssetOnItsNetwork(Asset asset) {
    // given
    stubs.stubCapitalConfig();
    var expected = Map.of(Asset.BTC, "0.00002", Asset.ETH, "0.0008", Asset.USDT, "3.2", Asset.USDC, "3.5").get(asset);

    // when
    var actual = adapter.withdrawalFee(asset);

    // then
    assertThat(actual).isEqualTo(new BigDecimal(expected));
  }

  @Test
  void shouldReportAnAssetWithoutItsNetworkAsUnavailable() {
    // given
    stubs.stubCapitalConfig(List.of(new CoinConfigResponse("USDT", "TetherUS",
      List.of(new NetworkResponse("TRX", "USDT", true, true, "1", "10", "9999999")))));

    // when / then
    assertThatThrownBy(() -> adapter.withdrawalFee(Asset.USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance reports no withdrawal fee for USDT on ETH");
  }

  @ParameterizedTest
  @EnumSource(Endpoint.class)
  void shouldReportAServerErrorAsUnavailableAfterThreeAttempts(Endpoint endpoint) {
    // given
    stubs.stubEveryMarket();
    var definition = endpoint.of(stubs);
    definition.answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueServerException.class)
      .hasMessage("Binance did not answer");
    server.verify(3, getRequestedFor(urlPathEqualTo(definition.path())));
  }

  @Test
  void shouldReportAServerErrorOnTheWithdrawalFeeAsUnavailableAfterThreeAttempts() {
    // given
    stubs.capitalConfig().answersEveryRequestWith(HttpStatus.BAD_GATEWAY);

    // when / then
    assertThatThrownBy(() -> adapter.withdrawalFee(Asset.ETH))
      .isInstanceOf(VenueServerException.class)
      .hasMessage("Binance did not answer");
    server.verify(3, getRequestedFor(urlPathEqualTo(stubs.capitalConfig().path())));
  }

  @Test
  void shouldReadTheMarketWhenASecondAttemptSucceeds() {
    // given
    stubs.stubEveryMarket();
    server.stubFor(get(urlPathEqualTo(stubs.tickerPrice().path())).atPriority(1)
      .inScenario("flaky").whenScenarioStateIs(Scenario.STARTED).willSetStateTo("recovered")
      .willReturn(serverError()));

    // when
    var actual = adapter.market(BTC_USDT);

    // then
    assertThat(actual.lastPrice()).isEqualTo(new BigDecimal("50000.00000000"));
    server.verify(2, getRequestedFor(urlPathEqualTo(stubs.tickerPrice().path())));
  }

  @Test
  void shouldReportASlowAnswerAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.tickerPrice().answersEveryRequestLate(Duration.ofSeconds(2));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueServerException.class)
      .hasMessage("Binance did not answer");
  }

  @Test
  void shouldReportAClientErrorAsARefusalWithoutTryingAgain() {
    // given
    stubs.stubEveryMarket();
    stubs.tradeFee().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueRefusedException.class)
      .isNotInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance refused a request built from our configuration with 401");
    server.verify(1, getRequestedFor(urlPathEqualTo(stubs.tradeFee().path())));
  }

  // Binance's 429 asks the caller to slow down, and 418 is the ban that follows ignored 429s: the
  // Venue is unavailable to us for now, which is not our configuration's fault.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportALimitedRateAsUnavailableWithoutTryingAgain(HttpStatus status) {
    // given
    stubs.stubEveryMarket();
    stubs.tickerPrice().answersEveryRequestWith(status);

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .isNotInstanceOf(VenueServerException.class)
      .hasMessage("Binance limited our request rate with " + status.value());
    server.verify(1, getRequestedFor(urlPathEqualTo(stubs.tickerPrice().path())));
  }

  // Binance sends Retry-After with a 429, which Feign turns into its RetryableException.
  @Test
  void shouldNotTryAgainAtOnceWhenTheVenueSaysWhenToRetry() {
    // given
    stubs.stubEveryMarket();
    stubs.tickerPrice().answersEveryRequestWith(aResponse().withStatus(429).withHeader("Retry-After", "1"));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .isNotInstanceOf(VenueServerException.class)
      .hasMessage("Binance limited our request rate with 429");
    server.verify(1, getRequestedFor(urlPathEqualTo(stubs.tickerPrice().path())));
  }

  @Test
  void shouldReportAnUnreadableBodyAsUnavailableWithoutTryingAgain() {
    // given
    stubs.stubEveryMarket();
    stubs.tickerPrice().answersEveryRequestWith(okJson("not json"));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .isNotInstanceOf(VenueServerException.class)
      .hasMessage("Binance gave an answer that cannot be read");
    server.verify(1, getRequestedFor(urlPathEqualTo(stubs.tickerPrice().path())));
  }

  @Test
  void shouldReportAnAnswerWithoutAPriceAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubTickerPrice("BTCUSDT", new TickerPriceResponse("BTCUSDT", null));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no price for BTCUSDT");
  }

  @Test
  void shouldReportMissingLimitsAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.exchangeInfo().answersEveryRequestWith(okJson("""
      {"symbols": [{"symbol": "BTCUSDT", "status": "TRADING", "baseAsset": "BTC", "quoteAsset": "USDT",
        "filters": [{"filterType": "PRICE_FILTER", "minPrice": "0.01"}]}]}
      """));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no LOT_SIZE and NOTIONAL limits for BTCUSDT");
  }

  @Test
  void shouldReportAMarketOfOtherAssetsAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.exchangeInfo().answersEveryRequestWith(okJson("""
      {"symbols": [{"symbol": "BTCUSDT", "status": "TRADING", "baseAsset": "USDT", "quoteAsset": "BTC", "filters": []}]}
      """));

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance lists BTCUSDT as USDT/BTC, expected BTC/USDT");
  }

  @Test
  void shouldReportAMissingTradeFeeAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubTradeFee("BTCUSDT", List.of());

    // when / then
    assertThatThrownBy(() -> adapter.market(BTC_USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no trade fee for BTCUSDT");
  }
}
