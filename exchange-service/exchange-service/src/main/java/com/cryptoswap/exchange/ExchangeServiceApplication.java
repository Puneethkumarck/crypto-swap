package com.cryptoswap.exchange;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ExchangeServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(ExchangeServiceApplication.class, args);
  }
}
