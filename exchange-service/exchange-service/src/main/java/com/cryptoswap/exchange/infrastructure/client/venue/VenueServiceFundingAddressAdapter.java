package com.cryptoswap.exchange.infrastructure.client.venue;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.domain.exchange.FundingAddressProvider;
import com.cryptoswap.exchange.infrastructure.client.venue.mapper.VenueQuoteMapper;
import com.cryptoswap.venue.client.VenueServiceClient;
import com.cryptoswap.venue.client.VenueServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// The Venue's funding address through venue-service-client, read by the sweep's Activity before it records anything
// (ADR-0002, ADR-0024). Every failure is thrown. An unavailable Venue and venue-service giving no answer or a 5xx are
// retryable, so the Activity is tried again within its bound; a 4xx (VenueServiceClientException), an answer that is
// not a funding address and one for another Asset than asked (VenueServiceResponseException) are not, and the
// Exchange stops for an operator at once (ADR-0019).
@Component
@RequiredArgsConstructor
class VenueServiceFundingAddressAdapter implements FundingAddressProvider {

  private final VenueServiceClient venueServiceClient;
  private final VenueQuoteMapper mapper;

  @Override
  public String fundingAddressOf(Asset asset) {
    com.cryptoswap.venue.api.model.FundingAddressResponse answer;
    try {
      answer = venueServiceClient.fundingAddress(mapper.toRequest(asset));
    } catch (com.cryptoswap.venue.client.VenueUnavailableException e) {
      throw VenueUnavailableException.reported(e);
    } catch (VenueServiceException e) {
      throw VenueServiceFailures.translate("funding address query", e,
        VenueServiceResponseException::notAFundingAddress);
    }
    var answered = mapper.toDomain(answer.asset());
    if (answered != asset) {
      throw VenueServiceResponseException.otherAsset(asset.name(), answered.name());
    }
    return answer.address();
  }
}
