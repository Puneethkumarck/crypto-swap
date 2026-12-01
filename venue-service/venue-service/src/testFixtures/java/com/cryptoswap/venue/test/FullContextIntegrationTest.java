package com.cryptoswap.venue.test;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// Binance is a stub on the shared WireMock server, whose URL reaches the service at start-up.
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @DynamicPropertySource
  static void vendorUrls(DynamicPropertyRegistry registry) {
    registry.add("application.clients.binance.url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
