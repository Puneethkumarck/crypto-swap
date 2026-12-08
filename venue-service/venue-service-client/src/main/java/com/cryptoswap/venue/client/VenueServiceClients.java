package com.cryptoswap.venue.client;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;

@NoArgsConstructor(access = PRIVATE)
public final class VenueServiceClients {

  public static VenueServiceClient create(ApplicationContext context, String baseUrl) {
    var feignClient = new FeignClientBuilder(context)
      .forType(VenueServiceFeignClient.class, "venue-service")
      .url(baseUrl)
      .customize(builder -> builder.options(VenueServiceFeignConfiguration.OPTIONS))
      .build();
    return new DefaultVenueServiceClient(feignClient);
  }
}
