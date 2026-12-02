package com.cryptoswap.venue.client;

import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.BTC_ETH_QUOTE_RESPONSE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.UNSUPPORTED_PAIR_ERROR;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.client.test.WireMockHolder;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The client as a consuming service gets it: from its auto-configuration, with a base URL that
// carries a path, against a WireMock stand-in for venue-service.
@SpringBootTest(classes = VenueServiceClientTest.ConsumingService.class, webEnvironment = NONE, properties = {
  "spring.cloud.openfeign.client.config.venue-service.read-timeout=2000"})
class VenueServiceClientTest {

  private static final String BASE_PATH = "/venue";
  private static final String QUOTES = BASE_PATH + "/internal/v1/quotes";
  private static final String FUNDING_ADDRESSES = BASE_PATH + "/internal/v1/funding-addresses";
  private static final String ETH_ADDRESS = "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final WireMockServer server = WireMockHolder.server();
  private final VenueServiceClient client;

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  static class ConsumingService {
  }

  @Autowired
  VenueServiceClientTest(VenueServiceClient client) {
    this.client = client;
  }

  @DynamicPropertySource
  static void venueServiceUrl(DynamicPropertyRegistry registry) {
    registry.add("application.clients.venue-service.url", () -> WireMockHolder.server().baseUrl() + BASE_PATH);
  }

  @BeforeEach
  void resetStubs() {
    server.resetAll();
  }

  @Test
  void shouldReturnTheQuote() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(okJson(JSON.writeValueAsString(BTC_ETH_QUOTE_RESPONSE))));

    // when
    var actual = client.quote(Asset.BTC, Asset.ETH);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(BTC_ETH_QUOTE_RESPONSE);
  }

  @Test
  void shouldAskTheInternalRouteUnderTheBaseUrlWithoutACredential() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(okJson(JSON.writeValueAsString(BTC_ETH_QUOTE_RESPONSE))));

    // when
    client.quote(Asset.USDT, Asset.USDC);

    // then
    server.verify(getRequestedFor(urlPathEqualTo(QUOTES))
      .withQueryParam("send", equalTo("USDT"))
      .withQueryParam("receive", equalTo("USDC"))
      .withHeader("Authorization", absent()));
  }

  // ADR-0019: a distinct exception the caller may retry, which a catch of VenueServiceException does
  // not swallow.
  @Test
  void shouldRaiseAnUnavailableVenueAsItsOwnRetryableException() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES))
      .willReturn(jsonResponse(JSON.writeValueAsString(VENUE_UNAVAILABLE_ERROR), 503)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueUnavailableException.class,
        exception -> assertThat(exception.error()).usingRecursiveComparison().isEqualTo(VENUE_UNAVAILABLE_ERROR))
      .isNotInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service reports the Venue unavailable");
  }

  // Feign makes any error answer with a Retry-After header a RetryableException; a proxy in front of
  // venue-service may add one.
  @Test
  void shouldRaiseAnUnavailableVenueThatSaysWhenToRetryAsItsOwnRetryableException() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES))
      .willReturn(jsonResponse(JSON.writeValueAsString(VENUE_UNAVAILABLE_ERROR), 503).withHeader("Retry-After", "1")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueUnavailableException.class,
        exception -> assertThat(exception.error()).usingRecursiveComparison().isEqualTo(VENUE_UNAVAILABLE_ERROR))
      .hasMessage("venue-service reports the Venue unavailable");
  }

  @Test
  void shouldRaiseAnErrorThatSaysWhenToRetryWithItsStatus() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES))
      .willReturn(jsonResponse(JSON.writeValueAsString(UNSUPPORTED_PAIR_ERROR), 429).withHeader("Retry-After", "1")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class,
        exception -> assertThat(new Failure(exception.status(), exception.error()))
          .usingRecursiveComparison().isEqualTo(new Failure(429, Optional.of(UNSUPPORTED_PAIR_ERROR))))
      .hasMessage("venue-service answered 429 CSW-VEN-0001");
  }

  @Test
  void shouldKeepTheVenueUnavailableCodeAsItsOwnConstant() {
    assertThat(VenueUnavailableException.CODE).isEqualTo(VENUE_UNAVAILABLE_ERROR.code());
  }

  @Test
  void shouldRaiseAnyOtherErrorWithItsCode() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES))
      .willReturn(jsonResponse(JSON.writeValueAsString(UNSUPPORTED_PAIR_ERROR), 400)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.ETH))
      .isInstanceOfSatisfying(VenueServiceException.class,
        exception -> assertThat(new Failure(exception.status(), exception.error()))
          .usingRecursiveComparison().isEqualTo(new Failure(400, Optional.of(UNSUPPORTED_PAIR_ERROR))))
      .hasMessage("venue-service answered 400 CSW-VEN-0001");
  }

  @Test
  void shouldRaiseAServiceUnavailableAnswerOfAnotherCode() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withStatus(503)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class,
        exception -> assertThat(new Failure(exception.status(), exception.error()))
          .usingRecursiveComparison().isEqualTo(new Failure(503, Optional.empty())))
      .hasMessage("venue-service answered 503");
  }

  @Test
  void shouldRaiseAnErrorWhoseBodyIsNotAnApiError() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withStatus(403).withBody("<html>no</html>")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class,
        exception -> assertThat(new Failure(exception.status(), exception.error()))
          .usingRecursiveComparison().isEqualTo(new Failure(403, Optional.empty())))
      .hasMessage("venue-service answered 403");
  }

  @Test
  void shouldRaiseASuccessfulAnswerThatIsNotJson() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withStatus(200)
      .withHeader("Content-Type", "text/html").withBody("<html>proxy</html>")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a quote");
  }

  @Test
  void shouldRaiseASuccessfulAnswerWithoutAQuote() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(okJson("{}")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a quote");
  }

  @ParameterizedTest
  @ValueSource(strings = {
    """
      {"send": "BTC", "receive": "ETH", "price": "1", "minimum": {}, "maximum": {}, "venueFeeRate": "0.001",
       "networkFee": {}}""",
    """
      {"send": "BTC", "receive": "ETH", "price": "1", "minimum": {"value": "1", "asset": "BTC"},
       "maximum": {"value": "2", "asset": "BTC"}, "venueFeeRate": "0.001", "networkFee": {"value": "0.1"}}"""})
  void shouldRaiseASuccessfulAnswerWithAnIncompleteAmount(String body) {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(okJson(body)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.BTC, Asset.ETH))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a quote");
  }

  @Test
  void shouldRaiseASuccessfulAnswerWithAnEmptyBody() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withStatus(200)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a quote");
  }

  @Test
  void shouldRaiseAnUnreachableService() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service could not be reached");
  }

  @Test
  void shouldRaiseAServiceThatDoesNotAnswerInTime() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES))
      .willReturn(okJson(JSON.writeValueAsString(BTC_ETH_QUOTE_RESPONSE)).withFixedDelay(5000)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service could not be reached");
  }

  // Answer headers followed by a body that breaks off, or stalls past the read timeout, are no answer:
  // the connection failed, as for a reset or timed-out one, and venue-service gave no quote it got wrong.
  @Test
  void shouldRaiseAnAnswerWhoseBodyBreaksOffAsAnUnreachableService() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK)));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class, exception -> assertThat(exception.status()).isZero())
      .hasMessage("venue-service could not be reached");
  }

  @Test
  void shouldRaiseASuccessfulAnswerOfBrokenJsonWithItsStatus() {
    // given
    server.stubFor(get(urlPathEqualTo(QUOTES)).willReturn(okJson("{\"send\": ")));

    // when / then
    assertThatThrownBy(() -> client.quote(Asset.ETH, Asset.BTC))
      .isInstanceOfSatisfying(VenueServiceException.class, exception -> assertThat(exception.status()).isEqualTo(200))
      .hasMessage("venue-service answered 200 without a quote");
  }

  @Test
  void shouldRaiseAFundingAddressAnswerWhoseBodyBreaksOffAsAnUnreachableService() {
    // given
    server.stubFor(get(urlPathEqualTo(FUNDING_ADDRESSES))
      .willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK)));

    // when / then
    assertThatThrownBy(() -> client.fundingAddress(Asset.ETH))
      .isInstanceOfSatisfying(VenueServiceException.class, exception -> assertThat(exception.status()).isZero())
      .hasMessage("venue-service could not be reached");
  }

  private record Failure(int status, Optional<?> error) {
  }

  @Test
  void shouldReturnTheFundingAddressAskedWithoutACredential() {
    // given
    var expected = new FundingAddressResponse(Asset.USDT, ETH_ADDRESS);
    server.stubFor(get(urlPathEqualTo(FUNDING_ADDRESSES)).willReturn(okJson(JSON.writeValueAsString(expected))));

    // when
    var actual = client.fundingAddress(Asset.USDT);

    // then
    assertThat(actual).isEqualTo(expected);
    server.verify(getRequestedFor(urlPathEqualTo(FUNDING_ADDRESSES))
      .withQueryParam("asset", equalTo("USDT"))
      .withHeader("Authorization", absent()));
  }

  @Test
  void shouldRaiseAnUnavailableVenueForAFundingAddress() {
    // given
    server.stubFor(get(urlPathEqualTo(FUNDING_ADDRESSES))
      .willReturn(jsonResponse(JSON.writeValueAsString(VENUE_UNAVAILABLE_ERROR), 503)));

    // when / then
    assertThatThrownBy(() -> client.fundingAddress(Asset.ETH))
      .isInstanceOf(VenueUnavailableException.class)
      .isNotInstanceOf(VenueServiceException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"asset\": \"ETH\"}", "{\"address\": \"0xabc\"}",
    "{\"asset\": \"ETH\", \"address\": \" \"}"})
  void shouldRaiseASuccessfulAnswerWithoutAFundingAddress(String body) {
    // given
    server.stubFor(get(urlPathEqualTo(FUNDING_ADDRESSES)).willReturn(okJson(body)));

    // when / then
    assertThatThrownBy(() -> client.fundingAddress(Asset.ETH))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a funding address");
  }

  @Test
  void shouldRaiseAFundingAddressAnswerThatIsNotJson() {
    // given
    server.stubFor(get(urlPathEqualTo(FUNDING_ADDRESSES)).willReturn(aResponse().withStatus(200)
      .withHeader("Content-Type", "text/html").withBody("<html>proxy</html>")));

    // when / then
    assertThatThrownBy(() -> client.fundingAddress(Asset.ETH))
      .isInstanceOf(VenueServiceException.class)
      .hasMessage("venue-service answered 200 without a funding address");
  }
}
