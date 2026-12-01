package com.cryptoswap.custody.test;

import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

// MySQL for custody-service's records and its outbox; Kafka for the deposit notifications it
// publishes (ADR-0014).
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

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

  // Spring Cloud Stream's Kafka binder reads its brokers from its own setting, which the
  // service connection above does not reach.
  @Bean
  DynamicPropertyRegistrar kafkaBinderBrokers(KafkaContainer kafka) {
    return registry -> registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
