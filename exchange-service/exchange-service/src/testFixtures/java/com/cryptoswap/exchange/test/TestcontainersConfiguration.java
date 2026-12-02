package com.cryptoswap.exchange.test;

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

  // The property the Kafka binder reads its brokers from; tests read the broker's address from it too.
  public static final String KAFKA_BROKERS = "spring.cloud.stream.kafka.binder.brokers";

  // The Temporal frontend's port inside the container; Testcontainers maps it to a free host port.
  private static final int TEMPORAL_FRONTEND = 7233;

  @Bean
  @ServiceConnection
  MySQLContainer mysqlContainer() {
    return new MySQLContainer(image("mysqlImage"));
  }

  @Bean
  @ServiceConnection
  KafkaContainer kafkaContainer() {
    return new KafkaContainer(image("kafkaImage"));
  }

  // Spring Cloud Stream's Kafka binder reads its brokers from configuration, not from the connection details
  // @ServiceConnection provides.
  @Bean
  DynamicPropertyRegistrar kafkaBinderBrokers(KafkaContainer kafkaContainer) {
    return registry -> registry.add(KAFKA_BROKERS, kafkaContainer::getBootstrapServers);
  }

  // The Temporal dev server (ADR-0005, ADR-0024), with its default namespace.
  @Bean
  GenericContainer<?> temporalContainer() {
    return new GenericContainer<>(image("temporalImage"))
      .withCommand("server", "start-dev", "--ip", "0.0.0.0", "--headless")
      .withExposedPorts(TEMPORAL_FRONTEND)
      // The CLI prints the frontend's address once the server is up.
      .waitingFor(Wait.forLogMessage(".*Temporal Server:.*\\n", 1));
  }

  // Spring Boot has no connection details for Temporal, so the worker and client are given the
  // container's address.
  @Bean
  DynamicPropertyRegistrar temporalTarget(GenericContainer<?> temporalContainer) {
    return registry -> registry.add("application.temporal.target",
      () -> temporalContainer.getHost() + ":" + temporalContainer.getMappedPort(TEMPORAL_FRONTEND));
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
