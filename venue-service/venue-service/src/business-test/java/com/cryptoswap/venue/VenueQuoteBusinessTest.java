package com.cryptoswap.venue;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.client.QuoteResult;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;

// exchange-service's view: it asks through venue-service-client, as a real consumer would.
class VenueQuoteBusinessTest extends BusinessTest {

  private final BinanceStubs binance;

  // What every quote must hold, whatever the pair; the figures themselves are the domain tests'.
  private record QuoteShape(Asset send, Asset receive, boolean positivePrice, Asset minimumAsset,
    Asset maximumAsset, boolean minimumBelowMaximum, String venueFeeRate, Asset networkFeeAsset,
    boolean positiveNetworkFee) {

    static QuoteShape of(VenueQuoteResponse quote) {
      return new QuoteShape(quote.send(), quote.receive(), new BigDecimal(quote.price()).signum() > 0,
        quote.minimum().asset(), quote.maximum().asset(),
        new BigDecimal(quote.minimum().value()).compareTo(new BigDecimal(quote.maximum().value())) < 0,
        quote.venueFeeRate(), quote.networkFee().asset(), new BigDecimal(quote.networkFee().value()).signum() > 0);
    }

    static QuoteShape expected(Asset send, Asset receive) {
      return new QuoteShape(send, receive, true, send, send, true, BinanceStubs.TAKER_FEE_RATE, receive, true);
    }
  }

  @Autowired
  VenueQuoteBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper) {
    super(port, context);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldQuoteEveryPairWhileTheVenueIsAvailable() {
    // given
    binance.stubEveryMarket();
    var pairs = Arrays.stream(Asset.values())
      .flatMap(send -> Arrays.stream(Asset.values()).filter(receive -> receive != send)
        .map(receive -> List.of(send, receive)))
      .toList();
    var expected = pairs.stream().map(pair -> QuoteShape.expected(pair.getFirst(), pair.getLast())).toList();

    // when
    var actual = pairs.stream().map(pair -> venueServiceClient.quote(pair.getFirst(), pair.getLast())).toList();

    // then
    assertThat(actual).hasSize(12).allSatisfy(result -> assertThat(result).isInstanceOf(QuoteResult.Quoted.class));
    assertThat(actual.stream().map(result -> QuoteShape.of(((QuoteResult.Quoted) result).quote())).toList())
      .isEqualTo(expected);
  }

  @Test
  void shouldReportAnUnavailableVenueAndNoPrice() {
    // given
    binance.stubEveryMarket();
    binance.exchangeInfo().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var result = venueServiceClient.quote(Asset.BTC, Asset.USDT);

    // then
    assertThat(result).isEqualTo(new QuoteResult.VenueUnavailable());
  }

  @Test
  void shouldReportAVenueThatDoesNotAnswerInTimeAsUnavailable() {
    // given
    binance.stubEveryMarket();
    binance.capitalConfig().answersEveryRequestLate(Duration.ofSeconds(2));

    // when
    var result = venueServiceClient.quote(Asset.ETH, Asset.USDC);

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
