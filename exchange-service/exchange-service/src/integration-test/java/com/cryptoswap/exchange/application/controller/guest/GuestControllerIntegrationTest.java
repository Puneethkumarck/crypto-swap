package com.cryptoswap.exchange.application.controller.guest;

import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_RECEIVE_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.PAIRS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.amount;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE_WITH_HIGH_VENUE_MINIMUM;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.ETH_USDT_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.VenueServiceFailureProvider.FAILURE_BODY;
import static com.cryptoswap.exchange.test.fixtures.VenueServiceRefusalProvider.UNPROCESSABLE_QUOTE_ERROR;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.fixtures.InvalidAmountProvider;
import com.cryptoswap.exchange.test.fixtures.VenueServiceFailureProvider;
import com.cryptoswap.exchange.test.fixtures.VenueServiceRefusalProvider;
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// The guest-estimate spec's worked example: BTC to ETH at 20, a Venue fee rate of 0.001, a network
// fee of 0.001 ETH, Venue limits 0.0001 to 100 BTC and the test profile's Margin of 0.005.
class GuestControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PAIR_MESSAGE = "A pair needs two different Assets, got ETH and ETH";
  private static final String INVALID_AMOUNT_MESSAGE = "The amount must be a positive decimal number such as 0.5";

  @Autowired
  GuestControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
  }

  @Test
  void shouldListTheAssetsWithTheirNetworkWithoutAskingTheVenue() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/assets")).andReturn();

    // then
    assertThat(responseReader.read(result, new TypeReference<List<AssetResponse>>() {
    })).isEqualTo(ASSETS_RESPONSE);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldListTheTwelvePairsWithoutAskingTheVenue() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/pairs")).andReturn();

    // then
    assertThat(responseReader.read(result, new TypeReference<List<PairResponse>>() {
    })).isEqualTo(PAIRS_RESPONSE);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldAnswerThePairsLimits() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, LimitsResponse.class)).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldKeepTheVenueMinimumWhenItIsLarger() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE_WITH_HIGH_VENUE_MINIMUM);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertThat(responseReader.read(result, LimitsResponse.class))
      .isEqualTo(new LimitsResponse(Asset.BTC, Asset.ETH, amount("0.01", Asset.BTC), amount("100", Asset.BTC)));
  }

  @Test
  void shouldEstimateAnAmountSent() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, EstimateResponse.class)).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
    assertThat(venueService.quoteQueries(QuoteQuery.BTC_ETH)).isEqualTo(1);
  }

  @Test
  void shouldAnswerTheSendAmountForAnAmountToReceive() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "RECEIVE", "10");

    // then
    assertThat(responseReader.read(result, EstimateResponse.class)).isEqualTo(BTC_ETH_RECEIVE_ESTIMATE_RESPONSE);
  }

  // Every field of the body, so that no fee, rate or Margin line can slip in.
  @Test
  void shouldAnswerNoFeeOrMarginLine() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertThat(result.getResponse().getContentAsString()).isEqualTo("""
      {"send":"BTC","receive":"ETH","side":"SEND",\
      "sendAmount":{"value":"0.5","asset":"BTC"},"receiveAmount":{"value":"9.93905","asset":"ETH"},\
      "minimum":{"value":"0.00010061","asset":"BTC"},"maximum":{"value":"100","asset":"BTC"}}""");
  }

  @Test
  void shouldTakeTrailingZerosPastTheDecimalsAsTheSameAmount() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5000000000");

    // then
    assertThat(responseReader.read(result, EstimateResponse.class)).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
  }

  @Test
  void shouldRefuseAnAmountBelowTheMinimum() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.0001");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.BELOW_MINIMUM,
      "The amount to send is below the minimum of 0.00010061 BTC");
  }

  @Test
  void shouldRefuseAnAmountAboveTheMaximum() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "100.00000001");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.ABOVE_MAXIMUM,
      "The amount to send is above the maximum of 100 BTC");
  }

  @Test
  void shouldRefuseAnAmountToReceiveThatNeedsMoreThanTheMaximum() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "RECEIVE", "2000");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.ABOVE_MAXIMUM,
      "The amount to send is above the maximum of 100 BTC");
  }

  @Test
  void shouldRefuseMoreDecimalsThanTheSendAssetWithoutAskingTheVenue() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.123456789");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS, "BTC allows at most 8 decimal places");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseMoreDecimalsThanTheReceiveAssetWithoutAskingTheVenue() throws Exception {
    // given
    venueService.stubQuote(ETH_USDT_QUOTE);

    // when
    var result = estimate("ETH", "USDT", "RECEIVE", "1.0000001");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS,
      "USDT allows at most 6 decimal places");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidAmountProvider.class)
  void shouldRefuseWhatIsNotAPositivePlainDecimalWithoutAskingTheVenue(String amount) throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", amount);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_AMOUNT, INVALID_AMOUNT_MESSAGE);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSidesForTheLimitsWithoutAskingTheVenue() throws Exception {
    // when
    var result = limits("ETH", "ETH");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR, PAIR_MESSAGE);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSidesForAnEstimateWithoutAskingTheVenue() throws Exception {
    // when
    var result = estimate("ETH", "ETH", "SEND", "1");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR, PAIR_MESSAGE);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownAssetForAnEstimateWithoutAskingTheVenue() throws Exception {
    // when
    var result = estimate("BTC", "DOGE", "SEND", "1");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
      "Unknown Asset DOGE; the Assets are BTC, ETH, USDT and USDC");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownAssetForTheLimitsWithoutAskingTheVenue() throws Exception {
    // when
    var result = limits("XRP", "ETH");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
      "Unknown Asset XRP; the Assets are BTC, ETH, USDT and USDC");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownSideWithoutAskingTheVenue() throws Exception {
    // when
    var result = estimate("BTC", "ETH", "BOTH", "1");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "Parameter side has an invalid value");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAMissingAmountWithoutAskingTheVenue() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("side", "SEND")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required parameter 'amount' is not present.");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAMissingSideWithoutAskingTheVenue() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("amount", "0.5")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required parameter 'side' is not present.");
    assertThat(venueService.quoteQueries()).isZero();
  }

  // An error is written as JSON whatever the caller accepts; were it not, the container would send
  // it to the /error page, which the security chain refuses with 401.
  @Test
  void shouldAnswerJsonToACallerThatAcceptsNoJson() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/assets").accept(MediaType.TEXT_PLAIN)).andReturn();

    // then
    assertApiError(result, HttpStatus.NOT_ACCEPTABLE, ErrorCodes.NOT_ACCEPTABLE,
      "Acceptable representations: [application/json].");
    assertThat(result.getResponse().getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
  }

  @Test
  void shouldReportAnUnavailableVenueWithNoEstimate() throws Exception {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @Test
  void shouldReportAnUnavailableVenueWithNoLimits() throws Exception {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @Test
  void shouldReportAPairWithNoAmountBetweenItsLimitsAsUnavailable() throws Exception {
    // given a network fee that needs more than the Venue's maximum to cover
    var btc = com.cryptoswap.venue.api.model.Asset.BTC;
    venueService.stubQuote(new VenueQuoteResponse(btc, com.cryptoswap.venue.api.model.Asset.ETH, "20",
      BTC_ETH_QUOTE.minimum(), new CryptoAmountResponse("1", btc), "0.001",
      new CryptoAmountResponse("10", com.cryptoswap.venue.api.model.Asset.ETH)));

    // when
    var result = limits("BTC", "ETH");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  // ADR-0019: the Guest's input was checked before the call, so a refused call is our bug, never a
  // 400; the body is the reason phrase and nothing of venue-service's answer.
  @ParameterizedTest
  @ArgumentsSource(VenueServiceRefusalProvider.class)
  void shouldAnswerASanitisedErrorWhenVenueServiceRefusesTheEstimateQuery(int status, ApiError error)
    throws Exception {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, status, error);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
  }

  @ParameterizedTest
  @ArgumentsSource(VenueServiceRefusalProvider.class)
  void shouldAnswerASanitisedErrorWhenVenueServiceRefusesTheLimitsQuery(int status, ApiError error) throws Exception {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, status, error);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
  }

  @Nested
  @ExtendWith(OutputCaptureExtension.class)
  class LoggingTests {

    @Test
    void shouldLogVenueServicesRefusalAtError(CapturedOutput output) throws Exception {
      // given
      venueService.stubError(QuoteQuery.BTC_ETH, 422, UNPROCESSABLE_QUOTE_ERROR);

      // when
      estimate("BTC", "ETH", "SEND", "0.5");

      // then
      assertThat(output.getOut()).containsPattern("ERROR .*Internal error code=" + ErrorCodes.INTERNAL_ERROR
        + " reason=venue-service refused the quote query with 422 CSW-VEN-0042: "
        + "venue-service could not process the quote query for BTC and ETH");
    }

    @Test
    void shouldLogTheCauseOfAFailingVenueServiceAtError(CapturedOutput output) throws Exception {
      // given
      venueService.stubBody(QuoteQuery.BTC_ETH, 502, FAILURE_BODY);

      // when
      limits("BTC", "ETH");

      // then
      assertThat(output.getOut()).containsPattern("ERROR .*Unavailable code=" + ErrorCodes.VENUE_UNAVAILABLE
        + " reason=venue-service answered 502");
    }

    @Test
    void shouldLogAnUnreachableVenueServiceAtError(CapturedOutput output) throws Exception {
      // given
      venueService.stubConnectionReset(QuoteQuery.BTC_ETH);

      // when
      estimate("BTC", "ETH", "SEND", "0.5");

      // then
      assertThat(output.getOut()).containsPattern("ERROR .*Unavailable code=" + ErrorCodes.VENUE_UNAVAILABLE
        + " reason=venue-service gave no answer");
    }
  }

  // ADR-0019: another crypto-swap service is treated as a vendor, so venue-service failing is the
  // retryable Venue-unavailable answer; the body is the reason phrase and nothing of venue-service's.
  @ParameterizedTest
  @ArgumentsSource(VenueServiceFailureProvider.class)
  void shouldReportAFailingVenueServiceAsUnavailableWithNoEstimate(int status, String body) throws Exception {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, status, body);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @ParameterizedTest
  @ArgumentsSource(VenueServiceFailureProvider.class)
  void shouldReportAFailingVenueServiceAsUnavailableWithNoLimits(int status, String body) throws Exception {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, status, body);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  // A reset connection, or a 200 whose body breaks off after the headers: venue-service gave no answer.
  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "MALFORMED_RESPONSE_CHUNK"})
  void shouldReportAnUnreachableVenueServiceAsUnavailableWithNoEstimate(Fault fault) throws Exception {
    // given
    venueService.stubFault(QuoteQuery.BTC_ETH, fault);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "MALFORMED_RESPONSE_CHUNK"})
  void shouldReportAnUnreachableVenueServiceAsUnavailableWithNoLimits(Fault fault) throws Exception {
    // given
    venueService.stubFault(QuoteQuery.BTC_ETH, fault);

    // when
    var result = limits("BTC", "ETH");

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @Test
  void shouldAnswerASanitisedErrorWhenVenueServiceAnswersSomethingThatIsNotAQuote() throws Exception {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 200, "{}");

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
  }

  private MvcResult limits(String send, String receive) throws Exception {
    return mockMvc.perform(get("/v1/guest/limits").param("send", send).param("receive", receive)).andReturn();
  }

  private MvcResult estimate(String send, String receive, String side, String amount) throws Exception {
    return mockMvc.perform(get("/v1/guest/estimates").param("send", send).param("receive", receive)
      .param("side", side).param("amount", amount)).andReturn();
  }
}
