package com.cryptoswap.custody;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableFeignClients(basePackages = "com.cryptoswap.custody.infrastructure.client")
public class CustodyServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(CustodyServiceApplication.class, args);
  }
}
