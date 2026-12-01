package com.cryptoswap.compliance.test;

import java.util.Objects;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  // The property the Kafka binder reads its brokers from; tests read the broker's address from it too.
  public static final String KAFKA_BROKERS = "spring.cloud.stream.kafka.binder.brokers";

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

  private static String image(String property) {
    return Objects.requireNonNull(System.getProperty(property), () -> "The build did not set " + property);
  }
}
