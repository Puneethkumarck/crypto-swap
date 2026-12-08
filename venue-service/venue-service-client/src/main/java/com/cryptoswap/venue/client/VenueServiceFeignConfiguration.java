package com.cryptoswap.venue.client;

import feign.Request;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;

class VenueServiceFeignConfiguration {

  static final Request.Options OPTIONS = new Request.Options(2000, TimeUnit.MILLISECONDS, 13000,
    TimeUnit.MILLISECONDS, true);

  @Bean
  Request.Options venueServiceOptions() {
    return OPTIONS;
  }
}
