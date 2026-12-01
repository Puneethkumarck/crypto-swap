package com.cryptoswap.venue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.client.VenueServiceException;
import com.cryptoswap.venue.client.VenueUnavailableException;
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
    assertThat(actual.stream().map(QuoteShape::of).toList()).hasSize(12).isEqualTo(expected);
  }

  // The client's own Venue-unavailable code and the service's agree (ADR-0019).
  @Test
  void shouldReportAnUnavailableVenueAndNoPrice() {
    // given
    binance.stubEveryMarket();
    binance.exchangeInfo().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> venueServiceClient.quote(Asset.BTC, Asset.USDT))
      .isInstanceOfSatisfying(VenueUnavailableException.class,
        exception -> assertThat(exception.error().code()).isEqualTo(VenueUnavailableException.CODE));
  }

  // ADR-0019: a Venue that refuses our credentials is not worth retrying, and names no vendor.
  @Test
  void shouldReportAVenueThatRefusesOurCredentialsAsAServerError() {
    // given
    binance.stubEveryMarket();
    binance.tradeFee().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

    // when / then
    assertThatThrownBy(() -> venueServiceClient.quote(Asset.BTC, Asset.USDT))
      .isInstanceOfSatisfying(VenueServiceException.class,
        exception -> assertThat(exception.status()).isEqualTo(500))
      .hasMessage("venue-service answered 500 CSW-VEN-0500");
  }

  @Test
  void shouldReportAVenueThatDoesNotAnswerInTimeAsUnavailable() {
    // given
    binance.stubEveryMarket();
    binance.capitalConfig().answersEveryRequestLate(Duration.ofSeconds(2));

    // when / then
    assertThatThrownBy(() -> venueServiceClient.quote(Asset.ETH, Asset.USDC))
      .isInstanceOf(VenueUnavailableException.class);
  }

  // Each Binance call answers in time, but the four together outlast the quote budget (2 s in the test
  // profile): venue-service answers 503 at the budget, inside the client's own read timeout.
  @Test
  void shouldReportAVenueSlowerThanTheQuoteBudgetAsUnavailable() {
    // given
    binance.stubEveryMarket();
    WireMockHolder.server().setGlobalFixedDelay(900);

    // when / then
    try {
      assertThatThrownBy(() -> venueServiceClient.quote(Asset.ETH, Asset.USDC))
        .isInstanceOfSatisfying(VenueUnavailableException.class,
          exception -> assertThat(exception.error().code()).isEqualTo(VenueUnavailableException.CODE));
    } finally {
      WireMockHolder.server().setGlobalFixedDelay(0);
    }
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
