package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "venue-service", url = "${application.clients.venue-service.url}", configuration = VenueServiceFeignConfiguration.class)
interface VenueServiceFeignClient {

  @GetMapping(VenueRoutes.QUOTES)
  @Nullable
  VenueQuoteResponse quote(@RequestParam("send") Asset send, @RequestParam("receive") Asset receive);

  @GetMapping(VenueRoutes.FUNDING_ADDRESSES)
  @Nullable
  FundingAddressResponse fundingAddress(@RequestParam("asset") Asset asset);
}
