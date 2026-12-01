package com.cryptoswap.exchange.infrastructure.client.venue;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.ETH_USDT_QUOTE;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.UNSUPPORTED_PAIR_ERROR;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.VenueServiceFailureException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.stubs.venue.QuoteQuery;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import tools.jackson.databind.ObjectMapper;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

// The adapter against a WireMock venue-service, through the real venue-service-client.
class VenueServiceTermsAdapterIntegrationTest extends FullContextIntegrationTest {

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

  @Test
  void shouldTreatAnyOtherErrorAnswerAsAFailure() {
    // given
    venueService.stubError(QuoteQuery.BTC_ETH, 400, UNSUPPORTED_PAIR_ERROR);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH))
      .isInstanceOf(VenueServiceFailureException.class)
      .hasMessage("venue-service gave no usable quote");
  }

  @Test
  void shouldTreatAServerErrorAsAFailure() {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 500, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH)).isInstanceOf(VenueServiceFailureException.class);
  }

  @Test
  void shouldTreatNoAnswerAsAFailure() {
    // given
    venueService.stubConnectionReset(QuoteQuery.BTC_ETH);

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH)).isInstanceOf(VenueServiceFailureException.class);
  }

  static Stream<VenueQuoteResponse> unusableQuotes() {
    var btc = com.cryptoswap.venue.api.model.Asset.BTC;
    var eth = com.cryptoswap.venue.api.model.Asset.ETH;
    return Stream.of(
      ETH_USDT_QUOTE,
      new VenueQuoteResponse(btc, eth, "twenty", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        BTC_ETH_QUOTE.networkFee()),
      new VenueQuoteResponse(btc, eth, "20", new CryptoAmountResponse("0.000000001", btc), BTC_ETH_QUOTE.maximum(),
        "0.001", BTC_ETH_QUOTE.networkFee()),
      new VenueQuoteResponse(btc, eth, "20", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        new CryptoAmountResponse("0.001", btc)),
      new VenueQuoteResponse(btc, eth, "-20", BTC_ETH_QUOTE.minimum(), BTC_ETH_QUOTE.maximum(), "0.001",
        BTC_ETH_QUOTE.networkFee()));
  }

  // venue-service answered 200 with terms the domain cannot use: another pair, a number that does not
  // parse, an amount finer than its Asset, a fee in the wrong Asset, a price that is not positive.
  @ParameterizedTest
  @MethodSource("unusableQuotes")
  void shouldTreatAnUnusableQuoteAsAFailure(VenueQuoteResponse quote) {
    // given
    venueService.stubBody(QuoteQuery.BTC_ETH, 200, objectMapper.writeValueAsString(quote));

    // when / then
    assertThatThrownBy(() -> adapter.terms(BTC_ETH)).isInstanceOf(VenueServiceFailureException.class);
  }
}
