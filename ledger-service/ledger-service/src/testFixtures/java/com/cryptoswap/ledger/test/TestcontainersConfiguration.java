package com.cryptoswap.ledger.test;

import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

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

  // The Spring Cloud Stream Kafka binder reads spring.kafka.bootstrap-servers, not the connection details that
  // @ServiceConnection supplies, so it is given the container's address here.
  @Bean
  DynamicPropertyRegistrar kafkaBinderBrokers(KafkaContainer kafkaContainer) {
    return registry -> registry.add("spring.cloud.stream.kafka.binder.brokers", kafkaContainer::getBootstrapServers);
  }

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
