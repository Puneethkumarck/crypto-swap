package com.cryptoswap.ledger.test;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  private static final Duration STARTUP_TIMEOUT_ON_A_LOADED_MACHINE = Duration.ofMinutes(3);

  @Bean
  @ServiceConnection
  MySQLContainer mysqlContainer() {
    return new MySQLContainer(image("mysqlImage"))
      .withStartupTimeoutSeconds((int) STARTUP_TIMEOUT_ON_A_LOADED_MACHINE.toSeconds());
  }

  @Bean
  @ServiceConnection
  KafkaContainer kafkaContainer() {
    return new KafkaContainer(image("kafkaImage")).withStartupTimeout(STARTUP_TIMEOUT_ON_A_LOADED_MACHINE);
  }

  @Bean
  DynamicPropertyRegistrar kafkaBinderBrokers(KafkaContainer kafkaContainer) {
    return registry -> registry.add("spring.cloud.stream.kafka.binder.brokers", kafkaContainer::getBootstrapServers);
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
