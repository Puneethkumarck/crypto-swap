package com.cryptoswap.venue.application.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

// @EnableResilientMethods turns on @Retryable on the Venue adapter's reads.
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class VenueConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
