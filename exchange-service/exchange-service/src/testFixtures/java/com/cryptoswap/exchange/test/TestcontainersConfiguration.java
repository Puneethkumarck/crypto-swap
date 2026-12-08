package com.cryptoswap.exchange.test;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  public static final String KAFKA_BROKERS = "spring.cloud.stream.kafka.binder.brokers";

  private static final Duration STARTUP_TIMEOUT_ON_A_LOADED_MACHINE = Duration.ofMinutes(3);
  private static final int TEMPORAL_FRONTEND = 7233;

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
    return registry -> registry.add(KAFKA_BROKERS, kafkaContainer::getBootstrapServers);
  }

  @Bean
  GenericContainer<?> temporalContainer() {
    return new GenericContainer<>(image("temporalImage"))
      .withCommand("server", "start-dev", "--ip", "0.0.0.0", "--headless")
      .withExposedPorts(TEMPORAL_FRONTEND)
      .waitingFor(Wait.forLogMessage(".*Temporal Server:.*\\n", 1))
      .withStartupTimeout(STARTUP_TIMEOUT_ON_A_LOADED_MACHINE);
  }

  @Bean
  DynamicPropertyRegistrar temporalTarget(GenericContainer<?> temporalContainer) {
    return registry -> registry.add("application.temporal.target",
      () -> temporalContainer.getHost() + ":" + temporalContainer.getMappedPort(TEMPORAL_FRONTEND));
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
