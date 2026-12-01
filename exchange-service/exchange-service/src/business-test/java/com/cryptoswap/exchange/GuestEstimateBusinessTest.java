package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.Network;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

// A Guest's view before creating an Exchange, through exchange-service-client, with venue-service
// a stub quoting the guest-estimate spec's worked example and the test profile's Margin of 0.005.
class GuestEstimateBusinessTest extends BusinessTest {

  private static final String ERROR_DOCS_URL = "https://errors.test/exchange";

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
    assertThat(assets).containsExactly(new AssetResponse(Asset.BTC, Network.BITCOIN, 8),
      new AssetResponse(Asset.ETH, Network.ETHEREUM, 18), new AssetResponse(Asset.USDT, Network.ETHEREUM, 6),
      new AssetResponse(Asset.USDC, Network.ETHEREUM, 6));
    assertThat(pairs).hasSize(12).allSatisfy(pair -> assertThat(pair.send()).isNotEqualTo(pair.receive()));
  }

  @Test
  void shouldAnswerThePairsLimits() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = exchangeServiceClient.limits(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(new LimitsResponse(Asset.BTC, Asset.ETH, btc("0.00010061"), btc("100")));
  }

  @Test
  void shouldEstimateOnEitherSide() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var sent = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5");
    var received = exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.RECEIVE, "10");

    // then
    assertThat(sent).isEqualTo(new EstimateResponse(Asset.BTC, Asset.ETH, Side.SEND, btc("0.5"),
      new CryptoAmountResponse("9.93905", Asset.ETH), btc("0.00010061"), btc("100")));
    assertThat(received).isEqualTo(new EstimateResponse(Asset.BTC, Asset.ETH, Side.RECEIVE, btc("0.50306588"),
      new CryptoAmountResponse("10", Asset.ETH), btc("0.00010061"), btc("100")));
    assertThat(venueService.quoteQueries("BTC", "ETH")).isEqualTo(2);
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
    assertThat(actual.error()).contains(error("CSW-EXC-0010", "BAD_REQUEST",
      "The amount to send is below the minimum of 0.00010061 BTC"));
  }

  @Test
  void shouldRefuseTooManyDecimalsWithoutAskingTheVenue() {
    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.123456789"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(400);
    assertThat(actual.error()).contains(error("CSW-EXC-0009", "BAD_REQUEST", "BTC allows at most 8 decimal places"));
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldReportAnUnavailableVenueTheGuestMayRetry() {
    // given
    venueService.stubError(503, VENUE_UNAVAILABLE_ERROR);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.estimate(Asset.BTC, Asset.ETH, Side.SEND, "0.5"));

    // then
    assertThat(actual.httpStatus()).isEqualTo(503);
    assertThat(actual.error()).contains(error("CSW-EXC-0012", "SERVICE_UNAVAILABLE", "Service Unavailable"));
  }

  private static ApiError error(String code, String status, String message) {
    return new ApiError(code, status, message, new ApiError.Detail(ERROR_DOCS_URL + "/" + code, Map.of()));
  }

  private static CryptoAmountResponse btc(String value) {
    return new CryptoAmountResponse(value, Asset.BTC);
  }
}
