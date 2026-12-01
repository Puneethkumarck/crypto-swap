package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_RECEIVE_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import com.cryptoswap.exchange.client.VenueUnavailableException;
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

// A Guest's view before creating an Exchange, through exchange-service-client, with venue-service
// a stub quoting the guest-estimate spec's worked example and the test profile's Margin of 0.005.
class GuestEstimateBusinessTest extends BusinessTest {

  @Autowired
  GuestEstimateBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper) {
    super(port, objectMapper);
  }

  @Test
  void shouldListTheAssetsAndPairs() {
    // when
    var assets = exchangeServiceClient.assets();
    var pairs = exchangeServiceClient.pairs();

    // then
    assertThat(assets).isEqualTo(ASSETS_RESPONSE);
    assertThat(pairs).hasSize(12).allSatisfy(pair -> assertThat(pair.send()).isNotEqualTo(pair.receive()));
  }

  @Test
  void shouldAnswerThePairsLimits() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = exchangeServiceClient.limits(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldEstimateOnEitherSide() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var sent = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");
    var received = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.RECEIVE, "10");

    // then
    assertThat(sent).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
    assertThat(received).isEqualTo(BTC_ETH_RECEIVE_ESTIMATE_RESPONSE);
    assertThat(venueService.quoteQueries(QuoteQuery.BTC_ETH)).isEqualTo(2);
  }

  @Test
  void shouldRefuseAnAmountOutsideTheLimits() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.0001"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(400);
    assertThat(actual.error()).contains(apiError(HttpStatus.BAD_REQUEST, ErrorCodes.BELOW_MINIMUM,
      "The amount to send is below the minimum of 0.00010061 BTC"));
  }

  @Test
  void shouldRefuseTooManyDecimalsWithoutAskingTheVenue() {
    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.123456789"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(400);
    assertThat(actual.error()).contains(apiError(HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS,
      "BTC allows at most 8 decimal places"));
    assertThat(venueService.quoteQueries()).isZero();
  }

  // The client's own Venue-unavailable code and the service's agree (ADR-0019).
  @Test
  void shouldReportAnUnavailableVenueTheGuestMayRetry() {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when
    var actual = catchThrowableOfType(VenueUnavailableException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(VenueUnavailableException.CODE).isEqualTo(ErrorCodes.VENUE_UNAVAILABLE);
    assertThat(actual.error()).isEqualTo(apiError(HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE,
      "Service Unavailable"));
  }
}
