package com.cryptoswap.exchange.infrastructure.client.venue;

import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.VENUE_UNAVAILABLE_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.InternalException;
import com.cryptoswap.exchange.domain.exceptions.RetryableException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

// The adapter against a WireMock venue-service, through the real venue-service-client. Every failure is thrown, so
// the sweep's Activity changes nothing and is tried again.
class VenueServiceFundingAddressAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final com.cryptoswap.venue.api.model.Asset VENUE_BTC = com.cryptoswap.venue.api.model.Asset.BTC;

  private final VenueServiceFundingAddressAdapter adapter;

  @Autowired
  VenueServiceFundingAddressAdapterIntegrationTest(ObjectMapper objectMapper,
    VenueServiceFundingAddressAdapter adapter) {
    super(objectMapper);
    this.adapter = adapter;
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldGiveTheVenuesFundingAddressForTheAsset(Asset asset) {
    // given
    var venueAsset = com.cryptoswap.venue.api.model.Asset.valueOf(asset.name());
    venueService.stubFundingAddress(new FundingAddressResponse(venueAsset, SOME_FUNDING_ADDRESS + asset));

    // when
    var actual = adapter.fundingAddressOf(asset);

    // then
    assertThat(actual).isEqualTo(SOME_FUNDING_ADDRESS + asset);
  }

  @Test
  void shouldReportAnUnavailableVenue() {
    // given
    venueService.stubFundingAddressBody(VENUE_BTC, 503, objectMapper.writeValueAsString(VENUE_UNAVAILABLE_ERROR));

    // when / then
    assertThatThrownBy(() -> adapter.fundingAddressOf(Asset.BTC))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("venue-service reports the Venue unavailable");
  }

  @Test
  void shouldReportAServerErrorAsRetryable() {
    // given
    venueService.stubFundingAddressBody(VENUE_BTC, 500, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.fundingAddressOf(Asset.BTC))
      .isInstanceOf(VenueServiceServerException.class)
      .isInstanceOf(RetryableException.class)
      .hasMessage("venue-service answered 500");
  }

  @Test
  void shouldReportARefusedQueryAsInternal() {
    // given
    venueService.stubFundingAddressBody(VENUE_BTC, 400, "");

    // when / then
    assertThatThrownBy(() -> adapter.fundingAddressOf(Asset.BTC))
      .isInstanceOf(VenueServiceClientException.class)
      .isInstanceOf(InternalException.class)
      .hasMessage("venue-service refused the funding address query with 400");
  }

  @Test
  void shouldReportTheAddressOfAnotherAsset() {
    // given
    venueService.stubFundingAddressBody(VENUE_BTC, 200, objectMapper.writeValueAsString(
      new FundingAddressResponse(com.cryptoswap.venue.api.model.Asset.ETH, SOME_FUNDING_ADDRESS)));

    // when / then
    assertThatThrownBy(() -> adapter.fundingAddressOf(Asset.BTC))
      .isInstanceOf(VenueServiceResponseException.class)
      .hasMessage("venue-service gave the funding address of ETH when asked for BTC");
  }

  @Test
  void shouldReportABodyThatIsNotAFundingAddress() {
    // given
    venueService.stubFundingAddressBody(VENUE_BTC, 200, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.fundingAddressOf(Asset.BTC))
      .isInstanceOf(VenueServiceResponseException.class)
      .hasMessage("venue-service answered without a usable funding address");
  }
}
