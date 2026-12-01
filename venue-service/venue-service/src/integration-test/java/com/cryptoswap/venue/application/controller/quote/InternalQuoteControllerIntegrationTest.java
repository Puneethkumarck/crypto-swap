package com.cryptoswap.venue.application.controller.quote;

import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.BTC_ETH_QUOTE_RESPONSE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.test.RestControllerAbstractTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.utility.MvcResponseReader;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

class InternalQuoteControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String QUOTES = "/internal/v1/quotes";

  private final BinanceStubs binance;

  @Autowired
  InternalQuoteControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldAnswerAQuoteWithEveryField() throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var mvcResult = perform(get(QUOTES).param("send", "BTC").param("receive", "ETH"));

    // then
    assertThat(mvcResult.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(MvcResponseReader.read(mvcResult, VenueQuoteResponse.class)).usingRecursiveComparison()
      .isEqualTo(BTC_ETH_QUOTE_RESPONSE);
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSides() throws Exception {
    // when
    var mvcResult = perform(get(QUOTES).param("send", "ETH").param("receive", "ETH"));

    // then
    assertBadRequestApiError(mvcResult, "CSW-VEN-0001", "A pair needs two different Assets, got ETH and ETH");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRefuseAnUnknownAssetWithoutCallingTheVenue() throws Exception {
    // when
    var mvcResult = perform(get(QUOTES).param("send", "DOGE").param("receive", "ETH"));

    // then
    assertBadRequestApiError(mvcResult, "CSW-VEN-0002", "Unknown Asset DOGE");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRefuseAQueryWithoutBothAssets() throws Exception {
    // when
    var mvcResult = perform(get(QUOTES).param("send", "BTC"));

    // then
    assertBadRequestApiError(mvcResult, "CSW-VEN-0004", "Required parameter 'receive' is not present.");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRefuseAMethodTheRouteDoesNotServe() throws Exception {
    // when
    var mvcResult = perform(post(QUOTES).param("send", "BTC").param("receive", "ETH"));

    // then
    assertApiError(mvcResult, HttpStatus.METHOD_NOT_ALLOWED, "CSW-VEN-0006", "Method 'POST' is not supported.");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldReportAnUnavailableVenueWithoutAPrice() throws Exception {
    // given
    binance.stubEveryMarket();
    binance.tickerPrice().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var mvcResult = perform(get(QUOTES).param("send", "USDT").param("receive", "BTC"));

    // then
    assertApiError(mvcResult, HttpStatus.SERVICE_UNAVAILABLE, "CSW-VEN-0003", "Service Unavailable");
  }

  // ADR-0019: a Venue that refuses a request built from our configuration is our fault, not the
  // caller's, and not worth retrying; the answer names no vendor.
  @Test
  void shouldAnswerASanitisedServerErrorWhenTheVenueRefusesOurRequest() throws Exception {
    // given
    binance.stubEveryMarket();
    binance.tradeFee().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

    // when
    var mvcResult = perform(get(QUOTES).param("send", "BTC").param("receive", "USDT"));

    // then
    assertApiError(mvcResult, HttpStatus.INTERNAL_SERVER_ERROR, "CSW-VEN-0500", "Internal Server Error");
  }

  @Test
  void shouldReportALimitedRateAsAnUnavailableVenue() throws Exception {
    // given
    binance.stubEveryMarket();
    binance.tickerPrice().answersEveryRequestWith(HttpStatus.TOO_MANY_REQUESTS);

    // when
    var mvcResult = perform(get(QUOTES).param("send", "BTC").param("receive", "USDT"));

    // then
    assertApiError(mvcResult, HttpStatus.SERVICE_UNAVAILABLE, "CSW-VEN-0003", "Service Unavailable");
  }

  @Test
  void shouldReportAHaltedMarketAsAnUnavailableVenue() throws Exception {
    // given
    binance.stubCapitalConfig();
    binance.stubMarket(BinanceStubs.ETH_USDC, "BREAK");

    // when
    var mvcResult = perform(get(QUOTES).param("send", "ETH").param("receive", "USDC"));

    // then
    assertApiError(mvcResult, HttpStatus.SERVICE_UNAVAILABLE, "CSW-VEN-0003", "Service Unavailable");
  }
}
