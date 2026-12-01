package com.cryptoswap.venue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.client.VenueUnavailableException;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;

// exchange-service's view: it asks through venue-service-client where on the Venue to sweep an Asset.
class FundingAddressBusinessTest extends BusinessTest {

  private final BinanceStubs binance;

  @Autowired
  FundingAddressBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper) {
    super(port, context);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldGiveTheFundingAddressOfEveryAsset() {
    // given
    binance.stubFundingAddresses();

    // when
    var actual = Arrays.stream(Asset.values()).map(venueServiceClient::fundingAddress).toList();

    // then
    assertThat(actual).containsExactly(
      new FundingAddressResponse(Asset.BTC, BinanceStubs.BTC_FUNDING_ADDRESS),
      new FundingAddressResponse(Asset.ETH, BinanceStubs.ETH_FUNDING_ADDRESS),
      new FundingAddressResponse(Asset.USDT, BinanceStubs.ETH_FUNDING_ADDRESS),
      new FundingAddressResponse(Asset.USDC, BinanceStubs.ETH_FUNDING_ADDRESS));
  }

  @Test
  void shouldReportAnUnavailableVenueAndNoAddress() {
    // given
    binance.depositAddress().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> venueServiceClient.fundingAddress(Asset.ETH))
      .isInstanceOfSatisfying(VenueUnavailableException.class,
        exception -> assertThat(exception.error().code()).isEqualTo(VenueUnavailableException.CODE));
  }

  // Each try answers within the read timeout, but three of them outlast the funding-address budget
  // (2 s in the test profile): venue-service answers 503 at the budget, inside the client's own read
  // timeout.
  @Test
  void shouldReportAVenueSlowerThanTheBudgetAsUnavailable() {
    // given
    binance.depositAddress().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);
    WireMockHolder.server().setGlobalFixedDelay(900);

    // when / then
    try {
      assertThatThrownBy(() -> venueServiceClient.fundingAddress(Asset.BTC))
        .isInstanceOfSatisfying(VenueUnavailableException.class,
          exception -> assertThat(exception.error().code()).isEqualTo(VenueUnavailableException.CODE));
    } finally {
      WireMockHolder.server().setGlobalFixedDelay(0);
    }
  }
}
