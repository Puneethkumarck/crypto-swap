package com.cryptoswap.venue.application.controller.funding;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.cryptoswap.venue.application.controller.funding.mapper.FundingAddressMapper;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.funding.FundingAddressService;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.WebAsyncTask;

@RestController
class InternalFundingAddressController {

  private final FundingAddressService fundingAddressService;
  private final FundingAddressMapper mapper;
  private final Duration timeout;

  InternalFundingAddressController(FundingAddressService fundingAddressService, FundingAddressMapper mapper,
    @Value("${application.funding-address.timeout}") Duration timeout) {
    this.fundingAddressService = fundingAddressService;
    this.mapper = mapper;
    this.timeout = timeout;
  }

  @GetMapping(VenueRoutes.FUNDING_ADDRESSES)
  WebAsyncTask<FundingAddressResponse> fundingAddress(@RequestParam Asset asset) {
    var domainAsset = mapper.toDomain(asset);
    var task = new WebAsyncTask<>(timeout.toMillis(),
      () -> mapper.toResponse(fundingAddressService.fundingAddress(domainAsset)));
    task.onTimeout(() -> {
      throw VenueUnavailableException.noAnswerWithin(timeout);
    });
    return task;
  }
}
