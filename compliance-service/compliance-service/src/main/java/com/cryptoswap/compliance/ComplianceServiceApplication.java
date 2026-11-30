package com.cryptoswap.compliance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ComplianceServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(ComplianceServiceApplication.class, args);
  }
}
