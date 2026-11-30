package com.cryptoswap.venue.application.controller.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class VenueQuoteControllerIntegrationTest extends FullContextIntegrationTest {

  private final MockMvc mockMvc;
  private final BinanceStubs binance = new BinanceStubs(WireMockHolder.server());

  @Autowired
  VenueQuoteControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
  }

  @Test
  void shouldAnswerAQuoteWithEveryField() throws Exception {
    // given
    binance.stubEveryMarket();

    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "BTC").param("receive", "ETH"))
      .andExpect(status().isOk())
      .andExpect(content().json("""
        {
          "send": "BTC",
          "receive": "ETH",
          "price": "16.666666666666666666",
          "minimum": {"value": "0.0001", "asset": "BTC"},
          "maximum": {"value": "6000", "asset": "BTC"},
          "venueFeeRate": "0.001",
          "networkFee": {"value": "0.0008", "asset": "ETH"}
        }
        """, org.springframework.test.json.JsonCompareMode.STRICT));
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSides() throws Exception {
    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "ETH").param("receive", "ETH"))
      .andExpect(status().isBadRequest())
      .andExpect(content().json(
        """
          {"code": "CSW-VEN-0001", "status": "BAD_REQUEST", "message": "A pair needs two different Assets, got ETH and ETH"}
          """));
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRefuseAnUnknownAssetWithoutCallingTheVenue() throws Exception {
    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "DOGE").param("receive", "ETH"))
      .andExpect(status().isBadRequest())
      .andExpect(content().json("""
        {"code": "CSW-VEN-0002", "status": "BAD_REQUEST", "message": "Unknown Asset DOGE"}
        """));
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRefuseAQueryWithoutBothAssets() throws Exception {
    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "BTC"))
      .andExpect(status().isBadRequest())
      .andExpect(content().json("""
        {"code": "CSW-VEN-0004", "status": "BAD_REQUEST"}
        """));
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldReportAnUnavailableVenueWithoutAPrice() throws Exception {
    // given
    binance.stubEveryMarket();
    binance.stubServerError(BinanceStubs.TICKER_PRICE);

    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "USDT").param("receive", "BTC"))
      .andExpect(status().isServiceUnavailable())
      .andExpect(content().json("""
        {"code": "CSW-VEN-0003", "status": "SERVICE_UNAVAILABLE", "message": "Service Unavailable", "details": null}
        """, org.springframework.test.json.JsonCompareMode.STRICT));
  }

  @Test
  void shouldReportAHaltedMarketAsAnUnavailableVenue() throws Exception {
    // given
    binance.stubCapitalConfig();
    binance.stubMarket(BinanceStubs.MARKETS.get(4), "BREAK");

    // when / then
    mockMvc.perform(get("/internal/v1/quotes").param("send", "ETH").param("receive", "USDC"))
      .andExpect(status().isServiceUnavailable())
      .andExpect(content().json("""
        {"code": "CSW-VEN-0003"}
        """));
  }
}
