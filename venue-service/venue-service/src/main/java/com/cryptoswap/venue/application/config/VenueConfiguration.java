package com.cryptoswap.venue.application.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class VenueConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
