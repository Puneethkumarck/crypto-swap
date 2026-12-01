package com.cryptoswap.ledger.test;

import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

// ledger-service calls no vendor and no other service, so the context needs only its MySQL and Kafka containers.
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }
}
