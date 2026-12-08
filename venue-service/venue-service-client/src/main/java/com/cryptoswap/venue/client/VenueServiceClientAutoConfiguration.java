package com.cryptoswap.venue.client;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableFeignClients(clients = VenueServiceFeignClient.class)
public class VenueServiceClientAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  VenueServiceClient venueServiceClient(VenueServiceFeignClient feignClient) {
    return new DefaultVenueServiceClient(feignClient);
  }
}
