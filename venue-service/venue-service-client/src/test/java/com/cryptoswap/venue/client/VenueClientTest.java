package com.cryptoswap.venue.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VenueClientTest {

  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());

  private VenueClient client;

  @BeforeAll
  static void start() {
    SERVER.start();
  }

  @AfterAll
  static void stop() {
    SERVER.stop();
  }

  @BeforeEach
  void setUp() {
    SERVER.resetAll();
    client = new VenueClient(URI.create(SERVER.baseUrl()), Duration.ofMillis(500));
  }

  @Test
  void shouldReturnTheQuote() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(okJson("""
      {
        "send": "BTC",
        "receive": "ETH",
        "price": "16.666666666666666666",
        "minimum": {"value": "0.0001", "asset": "BTC"},
        "maximum": {"value": "6000", "asset": "BTC"},
        "venueFeeRate": "0.001",
        "networkFee": {"value": "0.0008", "asset": "ETH"}
      }
      """)));
    var expected = new QuoteResult.Quoted(new VenueQuoteResponse(Asset.BTC, Asset.ETH, "16.666666666666666666",
      new CryptoAmountResponse("0.0001", Asset.BTC), new CryptoAmountResponse("6000", Asset.BTC), "0.001",
      new CryptoAmountResponse("0.0008", Asset.ETH)));

    // when
    var actual = client.quote(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAskTheInternalRouteWithoutACredential() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(aResponse().withStatus(503)
      .withHeader("Content-Type", "application/json")
      .withBody("{\"code\": \"CSW-VEN-0003\", \"status\": \"SERVICE_UNAVAILABLE\", \"message\": \"x\"}")));

    // when
    client.quote(Asset.USDT, Asset.USDC);

    // then
    SERVER.verify(getRequestedFor(urlPathEqualTo("/internal/v1/quotes"))
      .withQueryParam("send", equalTo("USDT"))
      .withQueryParam("receive", equalTo("USDC"))
      .withHeader("Authorization", absent()));
  }

  @Test
  void shouldReportAnUnavailableVenueAsSuchAndNotAsAQuote() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(aResponse().withStatus(503)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-VEN-0003", "status": "SERVICE_UNAVAILABLE", "message": "The Venue is unavailable"}
        """)));

    // when
    var actual = client.quote(Asset.ETH, Asset.BTC);

    // then
    assertThat(actual).isEqualTo(new QuoteResult.VenueUnavailable());
  }

  @Test
  void shouldRaiseAnyOtherErrorWithItsCode() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(aResponse().withStatus(400)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-VEN-0001", "status": "BAD_REQUEST", "message": "A pair needs two different Assets"}
        """)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.ETH))
      .isInstanceOfSatisfying(VenueServiceException.class, exception -> {
        assertThat(exception.status()).isEqualTo(400);
        assertThat(exception.error()).isEqualTo(
          new ApiError("CSW-VEN-0001", "BAD_REQUEST", "A pair needs two different Assets", null));
      })
      .hasMessage("venue-service answered 400 CSW-VEN-0001");
  }

  @Test
  void shouldRaiseAnErrorWithoutABody() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(aResponse().withStatus(403)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class, exception -> {
        assertThat(exception.status()).isEqualTo(403);
        assertThat(exception.error()).isNull();
      })
      .hasMessage("venue-service answered 403");
  }

  @Test
  void shouldRaiseAnUnreachableService() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes"))
      .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service could not be reached");
  }

  @Test
  void shouldRaiseAServiceThatDoesNotAnswerInTime() {
    // given
    SERVER.stubFor(get(urlPathEqualTo("/internal/v1/quotes")).willReturn(okJson("{}").withFixedDelay(2000)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service could not be reached");
  }
}
