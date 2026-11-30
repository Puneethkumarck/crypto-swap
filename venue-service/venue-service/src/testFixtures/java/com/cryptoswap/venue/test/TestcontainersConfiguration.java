package com.cryptoswap.venue.test;

import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

// venue-service has no Kafka consumer or producer yet, so it starts no Kafka container.
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  @Bean
  @ServiceConnection
  MySQLContainer mysqlContainer() {
    return new MySQLContainer(image("mysqlImage"));
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
