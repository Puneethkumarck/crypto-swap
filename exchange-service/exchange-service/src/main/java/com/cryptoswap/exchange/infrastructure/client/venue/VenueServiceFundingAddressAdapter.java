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
