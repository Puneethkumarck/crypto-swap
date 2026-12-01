package com.cryptoswap.exchange.test;

import com.cryptoswap.exchange.test.stubs.venue.VenueServiceStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The whole service on MySQL and Kafka containers, with venue-service a stub on the shared WireMock
// server (ADR-0016).
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;
  protected final VenueServiceStubs venueService;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
    this.venueService = new VenueServiceStubs(objectMapper, WireMockHolder.server());
  }

  @DynamicPropertySource
  static void calledServiceUrls(DynamicPropertyRegistry registry) {
    registry.add("application.clients.venue-service.url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
