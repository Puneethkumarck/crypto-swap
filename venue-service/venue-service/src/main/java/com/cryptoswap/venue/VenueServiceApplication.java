package com.cryptoswap.venue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VenueServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(VenueServiceApplication.class, args);
  }
}
