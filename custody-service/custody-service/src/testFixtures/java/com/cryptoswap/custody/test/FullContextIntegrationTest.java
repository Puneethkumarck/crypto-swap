package com.cryptoswap.custody.test;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @DynamicPropertySource
  static void stubbedClients(DynamicPropertyRegistry registry) {
    registry.add("application.clients.bitgo.url", WireMockHolder::baseUrl);
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
