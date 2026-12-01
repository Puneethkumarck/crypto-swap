package com.cryptoswap.venue.client;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;

// A client for a caller that learns venue-service's URL only at run time, such as venue-service's
// own business tests, which start it on a random port (ADR-0016). Every other caller takes the
// VenueServiceClient bean of the auto-configuration. It always takes the client's own timeouts.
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
