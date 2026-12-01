package com.cryptoswap.venue.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;

import feign.Request;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientFactory;
import org.springframework.context.annotation.Configuration;

// A consuming service that sets no timeout gets the client's own: venue-service answers a slow
// Venue within its quote budget, and the client waits a second longer (ADR-0019).
@SpringBootTest(classes = VenueServiceClientTimeoutsTest.ConsumingService.class, webEnvironment = NONE, properties = "application.clients.venue-service.url=http://venue-service.test")
class VenueServiceClientTimeoutsTest {

  private final FeignClientFactory feignClientFactory;

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  static class ConsumingService {
  }

  @Autowired
  VenueServiceClientTimeoutsTest(FeignClientFactory feignClientFactory) {
    this.feignClientFactory = feignClientFactory;
  }

  @Test
  void shouldConnectWithinTwoSecondsAndReadWithinElevenSeconds() {
    // given
    var expected = new Timeouts(2000, 11000);

    // when
    var options = feignClientFactory.getInstance("venue-service", Request.Options.class);

    // then
    assertThat(new Timeouts(options.connectTimeoutMillis(), options.readTimeoutMillis()))
      .isEqualTo(expected);
  }

  private record Timeouts(long connectMillis, long readMillis) {
  }
}
