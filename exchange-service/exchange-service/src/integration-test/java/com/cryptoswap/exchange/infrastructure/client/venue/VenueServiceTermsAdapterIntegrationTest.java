package com.cryptoswap.exchange.infrastructure.client.venue;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.ETH_USDT_QUOTE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.UNSUPPORTED_PAIR_ERROR;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.InternalException;
import com.cryptoswap.exchange.domain.exceptions.RetryableException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

// The adapter against a WireMock venue-service, through the real venue-service-client.
class VenueServiceTermsAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final VenueServiceTermsAdapter adapter;

  @Autowired
  VenueServiceTermsAdapterIntegrationTest(ObjectMapper objectMapper, VenueServiceTermsAdapter adapter) {
    super(objectMapper);
    this.adapter = adapter;
  }

  @Test
  void shouldTurnTheQuoteIntoTheVenuesTerms() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var actual = adapter.terms(BTC_ETH);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_TERMS);
    assertThat(venueService.quoteQueries(QuoteQuery.BTC_ETH)).isEqualTo(1);
  }

  @Test
  void shouldReportAnUnavailableVenue() {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 503, VENUE_UNAVAILABLE_ERROR);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("venue-service reports the Venue unavailable");
  }

  // ADR-0019: a refused call is our bug, so it is internal and not worth retrying. venue-service's
  // answer is in the message, for the ERROR log; the Guest never sees it.
  @Test
  void shouldReportARefusedQueryAsInternal() {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 400, UNSUPPORTED_PAIR_ERROR);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceClientException.class)
      .isInstanceOf(InternalException.class)
      .isNotInstanceOf(RetryableException.class)
      .hasMessage("venue-service refused the quote query with 400 CSW-VEN-0001: "
        + "A pair needs two different Assets, got ETH and ETH");
  }

  @Test
  void shouldReportARefusalWithoutAnErrorBody() {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 422, "");

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceClientException.class)
      .hasMessage("venue-service refused the quote query with 422");
  }

  // ADR-0019: venue-service failing is an unavailable vendor, retryable and answered 503, so it is not
  // an InternalException, which always answers 500.
  @Test
  void shouldReportAServerErrorAsRetryable() {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 500, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceServerException.class)
      .isInstanceOf(RetryableException.class)
      .isNotInstanceOf(InternalException.class)
      .hasMessage("venue-service answered 500");
  }

  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "MALFORMED_RESPONSE_CHUNK"})
  void shouldReportNoAnswerAsRetryable(Fault fault) {
    // given
    venueService.stubFault(QuoteQuery.BTC_ETH, fault);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceServerException.class)
      .isInstanceOf(RetryableException.class)
      .isNotInstanceOf(InternalException.class)
      .hasMessage("venue-service gave no answer");
  }

  @Test
  void shouldReportAQuoteForAnotherPair() {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 200, objectMapper.writeValueAsString(ETH_USDT_QUOTE));

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceResponseException.class)
      .hasMessage("venue-service quoted ETH to USDT when asked for BTC to ETH");
  }

  static Stream<String> unusableQuotes() {
    var btc = com.cryptoswap.venue.api.model.Asset.BTC;
    var eth = com.cryptoswap.venue.api.model.Asset.ETH;
    return Stream.of(
      new VenueQuoteResponse(btc, eth, "twenty", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        BTC_ETH_QUOTE.networkFee()),
      new VenueQuoteResponse(btc, eth, "20", new CryptoAmountResponse("0.000000001", btc), BTC_ETH_QUOTE.maximum(),
        "0.001", BTC_ETH_QUOTE.networkFee()),
      new VenueQuoteResponse(btc, eth, "20", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        new CryptoAmountResponse("0.001", btc)),
      new VenueQuoteResponse(btc, eth, "-20", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        BTC_ETH_QUOTE.networkFee()))
      .map(JSON::writeValueAsString);
  }

  // venue-service answered 200 with terms the domain cannot use: a number that does not parse, an
  // amount finer than its Asset, a fee in the wrong Asset, a price that is not positive; or with a
  // body that is not a quote at all.
  @ParameterizedTest
  @MethodSource("unusableQuotes")
  void shouldReportAnUnusableQuote(String body) {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 200, body);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceResponseException.class)
      .hasMessage("venue-service answered without a usable quote");
  }

  @Test
  void shouldReportABodyThatIsNotAQuote() {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 200, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceResponseException.class)
      .hasMessage("venue-service answered without a usable quote");
  }
}
