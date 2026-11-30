package com.cryptoswap.venue.infrastructure.binance;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.application.config.BinanceProperties;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.quote.Pair;
import com.cryptoswap.venue.domain.quote.VenueMarket;
import com.cryptoswap.venue.domain.quote.VenueUnavailableException;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BinanceVenueAdapterIntegrationTest {

  private static final String API_KEY = "test-api-key";
  private static final String SECRET_KEY = "test-secret-key";
  private static final Clock CLOCK = Clock.fixed(Instant.ofEpochMilli(1764547200000L), ZoneOffset.UTC);

  private final WireMockServer server = WireMockHolder.server();
  private final BinanceStubs stubs = new BinanceStubs(server);
  private final BinanceVenueAdapter adapter = new BinanceVenueAdapter(
    new BinanceProperties(server.baseUrl(), API_KEY, SECRET_KEY, Duration.ofSeconds(1), Duration.ofMillis(500)),
    CLOCK);

  @BeforeEach
  void resetStubs() {
    server.resetAll();
  }

  @Test
  void shouldReadTheMarketThatListsThePair() {
    // given
    stubs.stubEveryMarket();
    var expected = new VenueMarket(Asset.BTC, Asset.USDT, true, new BigDecimal("50000.00000000"),
      new BigDecimal("0.00001000"), new BigDecimal("9000.00000000"), new BigDecimal("5.00000000"),
      new BigDecimal("9000000.00000000"), new BigDecimal("0.001"));

    // when
    var direct = adapter.market(new Pair(Asset.BTC, Asset.USDT));
    var inverted = adapter.market(new Pair(Asset.USDT, Asset.BTC));

    // then
    assertThat(direct).isEqualTo(expected);
    assertThat(inverted).isEqualTo(expected);
  }

  @Test
  void shouldFindAMarketForEveryPair() {
    // given
    stubs.stubEveryMarket();

    // when / then
    Pair.all().forEach(pair -> {
      var market = adapter.market(pair);
      assertThat(java.util.Set.of(market.base(), market.quote())).containsExactlyInAnyOrder(pair.send(),
        pair.receive());
    });
  }

  @Test
  void shouldReportAMarketThatIsNotTrading() {
    // given
    stubs.stubMarket(BinanceStubs.MARKETS.getFirst(), "HALT");

    // when
    var market = adapter.market(new Pair(Asset.BTC, Asset.USDT));

    // then
    assertThat(market.trading()).isFalse();
  }

  @Test
  void shouldSignTheTradeFeeRequestWithoutSendingTheSecret() {
    // given
    stubs.stubEveryMarket();

    // when
    adapter.market(new Pair(Asset.ETH, Asset.BTC));

    // then
    server.verify(getRequestedFor(urlPathEqualTo(BinanceStubs.TRADE_FEE))
      .withHeader("X-MBX-APIKEY", equalTo(API_KEY))
      .withQueryParam("symbol", equalTo("ETHBTC"))
      .withQueryParam("timestamp", equalTo("1764547200000"))
      .withQueryParam("signature", matching("[0-9a-f]{64}")));
    server.verify(getRequestedFor(urlPathEqualTo(BinanceStubs.TICKER_PRICE))
      .withQueryParam("symbol", equalTo("ETHBTC")).withoutHeader("X-MBX-APIKEY"));
    assertThat(server.getAllServeEvents()).isNotEmpty().allSatisfy(event -> {
      assertThat(event.getRequest().getUrl()).doesNotContain(SECRET_KEY);
      assertThat(event.getRequest().getHeaders().all())
        .allSatisfy(header -> assertThat(header.values()).doesNotContain(SECRET_KEY));
    });
  }

  @Test
  void shouldReadTheWithdrawalFeeOfEachAssetOnItsNetwork() {
    // given
    stubs.stubCapitalConfig();

    // when / then
    assertThat(adapter.withdrawalFee(Asset.BTC)).isEqualByComparingTo("0.00002");
    assertThat(adapter.withdrawalFee(Asset.ETH)).isEqualByComparingTo("0.0008");
    assertThat(adapter.withdrawalFee(Asset.USDT)).isEqualByComparingTo("3.2");
    assertThat(adapter.withdrawalFee(Asset.USDC)).isEqualByComparingTo("3.5");
    server.verify(4, getRequestedFor(urlPathEqualTo(BinanceStubs.CAPITAL_CONFIG))
      .withHeader("X-MBX-APIKEY", equalTo(API_KEY))
      .withQueryParam("timestamp", equalTo("1764547200000"))
      .withQueryParam("signature", matching("[0-9a-f]{64}")));
  }

  @Test
  void shouldReportAnAssetWithoutItsNetworkAsUnavailable() {
    // given
    stubs.stubBody(BinanceStubs.CAPITAL_CONFIG, okJson("""
      [{"coin": "USDT", "networkList": [{"network": "TRX", "withdrawFee": "1"}]}]
      """));

    // when / then
    assertThatThrownBy(() -> adapter.withdrawalFee(Asset.USDT))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance reports no withdrawal fee for USDT on ETH");
  }

  @ParameterizedTest
  @ValueSource(strings = {BinanceStubs.TICKER_PRICE, BinanceStubs.EXCHANGE_INFO, BinanceStubs.TRADE_FEE})
  void shouldReportAServerErrorAsUnavailable(String path) {
    // given
    stubs.stubEveryMarket();
    stubs.stubServerError(path);

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessageStartingWith("Binance did not answer");
  }

  @Test
  void shouldReportAServerErrorOnTheWithdrawalFeeAsUnavailable() {
    // given
    stubs.stubServerError(BinanceStubs.CAPITAL_CONFIG);

    // when / then
    assertThatThrownBy(() -> adapter.withdrawalFee(Asset.ETH))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessageStartingWith("Binance did not answer");
  }

  @Test
  void shouldReportASlowAnswerAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubDelay(BinanceStubs.TICKER_PRICE, Duration.ofSeconds(2));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessageStartingWith("Binance did not answer");
  }

  @Test
  void shouldReportAnUnreadableBodyAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubBody(BinanceStubs.TICKER_PRICE, okJson("not json"));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessageStartingWith("Binance did not answer");
  }

  @Test
  void shouldReportAnAnswerWithoutAPriceAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubBody(BinanceStubs.TICKER_PRICE, okJson("{\"symbol\": \"BTCUSDT\"}"));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no price for BTCUSDT");
  }

  @Test
  void shouldReportMissingLimitsAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubBody(BinanceStubs.EXCHANGE_INFO, okJson("""
      {"symbols": [{"symbol": "BTCUSDT", "status": "TRADING", "baseAsset": "BTC", "quoteAsset": "USDT",
        "filters": [{"filterType": "PRICE_FILTER", "minPrice": "0.01"}]}]}
      """));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no LOT_SIZE and NOTIONAL limits for BTCUSDT");
  }

  @Test
  void shouldReportAMarketOfOtherAssetsAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubBody(BinanceStubs.EXCHANGE_INFO, okJson("""
      {"symbols": [{"symbol": "BTCUSDT", "status": "TRADING", "baseAsset": "USDT", "quoteAsset": "BTC", "filters": []}]}
      """));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance lists BTCUSDT as USDT/BTC, expected BTC/USDT");
  }

  @Test
  void shouldReportAMissingTradeFeeAsUnavailable() {
    // given
    stubs.stubEveryMarket();
    stubs.stubBody(BinanceStubs.TRADE_FEE, okJson("[]"));

    // when / then
    assertThatThrownBy(() -> adapter.market(new Pair(Asset.BTC, Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no trade fee for BTCUSDT");
  }
}
