package com.cryptoswap.venue.client;

import feign.Request;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;

// The client's own timeouts, applied to it alone; a consuming service may override them under
// spring.cloud.openfeign.client.config.venue-service. venue-service answers a quote within its
// 10 s budget, a 503 when the Venue is slower, so the client reads for one second longer
// (Architecture Standards: the measured p99 plus 1 s, never above 30 s).
class VenueServiceFeignConfiguration {

  static final Request.Options OPTIONS = new Request.Options(2000, TimeUnit.MILLISECONDS, 11000,
    TimeUnit.MILLISECONDS, true);

  @Bean
  Request.Options venueServiceOptions() {
    return OPTIONS;
  }
}
