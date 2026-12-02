package com.cryptoswap.venue.application.config;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrderClaim;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalClaim;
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

  @Bean
  VenueOrderClaim venueOrderClaim(VenueOrderProperties properties) {
    return new VenueOrderClaim(properties.claim());
  }

  @Bean
  WithdrawalClaim withdrawalClaim(WithdrawalProperties properties) {
    return new WithdrawalClaim(properties.claim());
  }
}
