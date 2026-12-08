package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_RECEIVE_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.PAIRS_RESPONSE;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import com.cryptoswap.exchange.client.VenueUnavailableException;
import com.cryptoswap.exchange.test.fixtures.VenueServiceRefusalProvider;
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

class GuestEstimateBusinessTest extends BusinessTest {

  private static final Refusal SANITISED_ERROR = new Refusal(500, Optional.of(apiError(
    HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error")));

  private static final ApiError UNAVAILABLE_ERROR = apiError(HttpStatus.SERVICE_UNAVAILABLE,
    VenueUnavailableException.CODE, "Service Unavailable");

  private record Refusal(int httpStatus, Optional<ApiError> error) {

    static Refusal of(ExchangeServiceException exception) {
      return new Refusal(exception.httpStatus(), exception.error());
    }
  }

  @Autowired
  GuestEstimateBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper) {
    super(port, objectMapper);
  }

  @Test
  void shouldListTheAssets() {
    // when
    var actual = exchangeServiceClient.assets();

    // then
    assertThat(actual).isEqualTo(ASSETS_RESPONSE);
  }

  @Test
  void shouldListThePairs() {
    // when
    var actual = exchangeServiceClient.pairs();

    // then
    assertThat(actual).isEqualTo(PAIRS_RESPONSE);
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
  void shouldEstimateAnAmountSent() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
    assertThat(venueService.quoteQueries(QuoteQuery.BTC_ETH)).isEqualTo(1);
  }

  @Test
  void shouldAnswerTheSendAmountForAnAmountToReceive() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.RECEIVE, "10");

    // then
    assertThat(actual).isEqualTo(BTC_ETH_RECEIVE_ESTIMATE_RESPONSE);
  }

  @Test
  void shouldRefuseAnAmountOutsideTheLimits() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    var expected = new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST, ErrorCodes.BELOW_MINIMUM,
      "The amount to send is below the minimum of 0.00010061 BTC")));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.0001"));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRefuseTooManyDecimalsWithoutAskingTheVenue() {
    // given
    var expected = new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS,
      "BTC allows at most 8 decimal places")));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.123456789"));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(expected);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldReportAnUnavailableVenueTheGuestMayRetry() {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when
    var actual = catchThrowableOfType(VenueUnavailableException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.error()).isEqualTo(UNAVAILABLE_ERROR);
    assertThat(VenueUnavailableException.CODE).isEqualTo(ErrorCodes.VENUE_UNAVAILABLE);
  }

  @ParameterizedTest
  @ArgumentsSource(VenueServiceRefusalProvider.class)
  void shouldAnswerASanitisedErrorWhenVenueServiceRefusesTheEstimateQuery(int status,
    com.cryptoswap.venue.api.model.ApiError error) {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, status, error);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(SANITISED_ERROR);
  }

  @ParameterizedTest
  @ArgumentsSource(VenueServiceRefusalProvider.class)
  void shouldAnswerASanitisedErrorWhenVenueServiceRefusesTheLimitsQuery(int status,
    com.cryptoswap.venue.api.model.ApiError error) {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, status, error);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.limits(Asset.BTC, Asset.ETH));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(SANITISED_ERROR);
  }

  @Test
  void shouldAnswerASlowVenueServiceBeforeTheClientTimesOut() {
    // given
    venueService.stubQuoteLate(BTC_ETH_QUOTE, Duration.ofSeconds(14));

    // when
    var actual = catchThrowableOfType(VenueUnavailableException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.error()).isEqualTo(UNAVAILABLE_ERROR);
  }

  @Test
  void shouldAnswerASlowVenueServiceForTheLimitsBeforeTheClientTimesOut() {
    // given
    venueService.stubQuoteLate(BTC_ETH_QUOTE, Duration.ofSeconds(14));

    // when
    var actual = catchThrowableOfType(VenueUnavailableException.class,
      () -> exchangeServiceClient.limits(Asset.BTC, Asset.ETH));

    // then
    assertThat(actual.error()).isEqualTo(UNAVAILABLE_ERROR);
  }
}
