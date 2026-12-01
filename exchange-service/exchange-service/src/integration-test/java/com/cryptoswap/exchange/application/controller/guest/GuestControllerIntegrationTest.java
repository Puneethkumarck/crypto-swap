package com.cryptoswap.exchange.application.controller.guest;

import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_RECEIVE_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.amount;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE_WITH_HIGH_VENUE_MINIMUM;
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
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// The guest-estimate spec's worked example: BTC to ETH at 20, a Venue fee rate of 0.001, a network
// fee of 0.001 ETH, Venue limits 0.0001 to 100 BTC and the test profile's Margin of 0.005.
class GuestControllerIntegrationTest extends RestControllerAbstractTest {

  @Autowired
  GuestControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
  }

  @Test
  void shouldListTheAssetsWithTheirNetworkWithoutAskingTheVenue() throws Exception {
    // given
    var expected = ASSETS_RESPONSE;

    // when
    var result = mockMvc.perform(get("/v1/guest/assets")).andReturn();

    // then
    assertThat(responseReader.read(result, new TypeReference<List<AssetResponse>>() {
    })).isEqualTo(expected);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldListTheTwelvePairs() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/pairs")).andReturn();

    // then
    var pairs = responseReader.read(result, new TypeReference<List<PairResponse>>() {
    });
    assertThat(pairs).hasSize(12).doesNotHaveDuplicates()
      .allSatisfy(pair -> assertThat(pair.send()).isNotEqualTo(pair.receive()))
      .contains(new PairResponse(Asset.BTC, Asset.ETH), new PairResponse(Asset.USDC, Asset.USDT));
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldAnswerThePairsLimits() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = mockMvc.perform(get("/v1/guest/limits").param("send", "BTC").param("receive", "ETH")).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, LimitsResponse.class)).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldKeepTheVenueMinimumWhenItIsLarger() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE_WITH_HIGH_VENUE_MINIMUM);

    // when
    var result = mockMvc.perform(get("/v1/guest/limits").param("send", "BTC").param("receive", "ETH")).andReturn();

    // then
    assertThat(responseReader.read(result, LimitsResponse.class))
      .isEqualTo(new LimitsResponse(Asset.BTC, Asset.ETH, amount("0.01", Asset.BTC), amount("100", Asset.BTC)));
  }

  @Test
  void shouldEstimateAnAmountSent() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    var expected = BTC_ETH_SEND_ESTIMATE_RESPONSE;

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, EstimateResponse.class)).isEqualTo(expected);
    assertThat(venueService.quoteQueries(QuoteQuery.BTC_ETH)).isEqualTo(1);
  }

  @Test
  void shouldAnswerTheSendAmountForAnAmountToReceive() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    var expected = BTC_ETH_RECEIVE_ESTIMATE_RESPONSE;

    // when
    var result = estimate("BTC", "ETH", "RECEIVE", "10");

    // then
    assertThat(responseReader.read(result, EstimateResponse.class)).isEqualTo(expected);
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
  void shouldRefuseMoreDecimalsThanTheAssetWithoutAskingTheVenue() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var sent = estimate("BTC", "ETH", "SEND", "0.123456789");
    var received = estimate("ETH", "USDT", "RECEIVE", "1.0000001");

    // then
    assertApiError(sent, HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS, "BTC allows at most 8 decimal places");
    assertApiError(received, HttpStatus.BAD_REQUEST, ErrorCodes.TOO_MANY_DECIMALS,
      "USDT allows at most 6 decimal places");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldTakeTrailingZerosPastTheDecimalsAsTheSameAmount() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5000000000");

    // then
    assertThat(responseReader.read(result, EstimateResponse.class).sendAmount()).isEqualTo(amount("0.5", Asset.BTC));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "abc", "1e-3", "1,5", ".5", "1.", ""})
  void shouldRefuseWhatIsNotAPositivePlainDecimalWithoutAskingTheVenue(String amount) throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = estimate("BTC", "ETH", "SEND", amount);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_AMOUNT,
      "The amount must be a positive decimal number such as 0.5");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSidesWithoutAskingTheVenue() throws Exception {
    // when
    var limits = mockMvc.perform(get("/v1/guest/limits").param("send", "ETH").param("receive", "ETH")).andReturn();
    var estimate = estimate("ETH", "ETH", "SEND", "1");

    // then
    var message = "A pair needs two different Assets, got ETH and ETH";
    assertApiError(limits, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR, message);
    assertApiError(estimate, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR, message);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownAssetWithoutAskingTheVenue() throws Exception {
    // when
    var result = estimate("BTC", "DOGE", "SEND", "1");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
      "Unknown Asset DOGE; the Assets are BTC, ETH, USDT and USDC");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownSide() throws Exception {
    // when
    var result = estimate("BTC", "ETH", "BOTH", "1");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "Parameter side has an invalid value");
  }

  @Test
  void shouldRefuseAMissingAmount() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("side", "SEND")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required parameter 'amount' is not present.");
  }

  @Test
  void shouldRefuseAMissingSide() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("amount", "0.5")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required parameter 'side' is not present.");
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnUnknownAssetForTheLimits() throws Exception {
    // when
    var result = mockMvc.perform(get("/v1/guest/limits").param("send", "XRP").param("receive", "ETH")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
      "Unknown Asset XRP; the Assets are BTC, ETH, USDT and USDC");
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
  void shouldReportAnUnavailableVenueWithNoAmount() throws Exception {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when
    var estimate = estimate("BTC", "ETH", "SEND", "0.5");
    var limits = mockMvc.perform(get("/v1/guest/limits").param("send", "BTC").param("receive", "ETH")).andReturn();

    // then
    assertApiError(estimate, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
    assertApiError(limits, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @Test
  void shouldReportAPairWithNoAmountBetweenItsLimitsAsUnavailable() throws Exception {
    // given a network fee that needs more than the Venue's maximum to cover
    var btc = com.cryptoswap.venue.api.model.Asset.BTC;
    venueService.stubQuote(new com.cryptoswap.venue.api.model.VenueQuoteResponse(btc,
      com.cryptoswap.venue.api.model.Asset.ETH, "20", BTC_ETH_QUOTE.minimum(),
      new com.cryptoswap.venue.api.model.CryptoAmountResponse("1", btc), "0.001",
      new com.cryptoswap.venue.api.model.CryptoAmountResponse("10", com.cryptoswap.venue.api.model.Asset.ETH)));

    // when
    var result = mockMvc.perform(get("/v1/guest/limits").param("send", "BTC").param("receive", "ETH")).andReturn();

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE, "Service Unavailable");
  }

  @Test
  void shouldAnswerASanitisedErrorWhenVenueServiceFails() throws Exception {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 500, "{\"code\":\"CSW-VEN-0500\",\"message\":\"Binance said no\"}");

    // when
    var result = estimate("BTC", "ETH", "SEND", "0.5");

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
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

  private MvcResult estimate(String send, String receive, String side, String amount) throws Exception {
    return mockMvc.perform(get("/v1/guest/estimates").param("send", send).param("receive", receive)
      .param("side", side).param("amount", amount)).andReturn();
  }

}
