package com.cryptoswap.venue.application.controller.funding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.test.RestControllerAbstractTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.utility.MvcResponseReader;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

class InternalFundingAddressControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String FUNDING_ADDRESSES = "/internal/v1/funding-addresses";

  private final BinanceStubs binance;

  @Autowired
  InternalFundingAddressControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldAnswerTheAssetAndItsAddress() throws Exception {
    // given
    binance.stubFundingAddresses();

    // when
    var mvcResult = perform(get(FUNDING_ADDRESSES).param("asset", "USDT"));

    // then
    assertThat(mvcResult.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(MvcResponseReader.read(mvcResult, FundingAddressResponse.class))
      .isEqualTo(new FundingAddressResponse(Asset.USDT, BinanceStubs.ETH_FUNDING_ADDRESS));
  }

  @Test
  void shouldRefuseAnUnknownAssetWithoutCallingTheVenue() throws Exception {
    // when
    var mvcResult = perform(get(FUNDING_ADDRESSES).param("asset", "DOGE"));

    // then
    assertBadRequestApiError(mvcResult, "CSW-VEN-0002", "Unknown Asset DOGE");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldAnswerServiceUnavailableWhenTheVenueGivesNoUsableAddress() throws Exception {
    // given
    binance.depositAddress().answersEveryRequestWith(HttpStatus.BAD_GATEWAY);

    // when
    var mvcResult = perform(get(FUNDING_ADDRESSES).param("asset", "BTC"));

    // then
    assertApiError(mvcResult, HttpStatus.SERVICE_UNAVAILABLE, "CSW-VEN-0003", "Service Unavailable");
  }

  @Test
  void shouldAnswerASanitisedServerErrorWhenTheVenueRefusesOurCredentials() throws Exception {
    // given
    binance.depositAddress().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

    // when
    var mvcResult = perform(get(FUNDING_ADDRESSES).param("asset", "BTC"));

    // then
    assertApiError(mvcResult, HttpStatus.INTERNAL_SERVER_ERROR, "CSW-VEN-0500", "Internal Server Error");
  }
}
