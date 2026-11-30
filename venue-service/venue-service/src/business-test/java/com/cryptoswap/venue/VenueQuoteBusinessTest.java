package com.cryptoswap.venue;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.client.QuoteResult;
import com.cryptoswap.venue.client.VenueClient;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

class VenueQuoteBusinessTest extends BusinessTest {

  private final BinanceStubs binance = new BinanceStubs(WireMockHolder.server());
  private final VenueClient client;

  @Autowired
  VenueQuoteBusinessTest(@LocalServerPort int port) {
    super(port);
    this.client = new VenueClient(URI.create(serviceUrl), Duration.ofSeconds(5));
  }

  @Test
  void shouldQuoteEveryPairWhileTheVenueIsAvailable() {
    // given
    binance.stubEveryMarket();

    // when / then
    Arrays.stream(Asset.values()).forEach(send -> Arrays.stream(Asset.values()).filter(receive -> receive != send)
      .forEach(receive -> {
        var result = client.quote(send, receive);
        assertThat(result).isInstanceOfSatisfying(QuoteResult.Quoted.class, quoted -> {
          var quote = quoted.quote();
          assertThat(quote.send()).isEqualTo(send);
          assertThat(quote.receive()).isEqualTo(receive);
          assertThat(new BigDecimal(quote.price())).isPositive();
          assertThat(quote.minimum().asset()).isEqualTo(send);
          assertThat(quote.maximum().asset()).isEqualTo(send);
          assertThat(new BigDecimal(quote.minimum().value())).isLessThan(new BigDecimal(quote.maximum().value()));
          assertThat(new BigDecimal(quote.venueFeeRate())).isEqualByComparingTo("0.001");
          assertThat(quote.networkFee().asset()).isEqualTo(receive);
          assertThat(new BigDecimal(quote.networkFee().value())).isPositive();
        });
      }));
  }

  @Test
  void shouldReportAnUnavailableVenueAndNoPrice() {
    // given
    binance.stubEveryMarket();
    binance.stubServerError(BinanceStubs.EXCHANGE_INFO);

    // when
    var result = client.quote(Asset.BTC, Asset.USDT);

    // then
    assertThat(result).isEqualTo(new QuoteResult.VenueUnavailable());
  }

  @Test
  void shouldReportAVenueThatDoesNotAnswerInTimeAsUnavailable() {
    // given
    binance.stubEveryMarket();
    binance.stubDelay(BinanceStubs.CAPITAL_CONFIG, Duration.ofSeconds(3));

    // when
    var result = client.quote(Asset.ETH, Asset.USDC);

    // then
    assertThat(result).isEqualTo(new QuoteResult.VenueUnavailable());
  }

  @Test
  void shouldRefuseAPathOutsideTheInternalRoutes() throws Exception {
    // given
    binance.stubEveryMarket();
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + "/v1/quotes?send=BTC&receive=ETH")).GET().build();

    // when
    int status;
    try (var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      status = http.send(request, BodyHandlers.discarding()).statusCode();
    }

    // then
    assertThat(status).isEqualTo(403);
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }
}
