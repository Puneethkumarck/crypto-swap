package com.cryptoswap.exchange;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.exchange.client.ExchangeServiceClient;
import com.cryptoswap.exchange.client.ExchangeServiceClients;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.exchange.test.WireMockHolder;
import com.cryptoswap.exchange.test.stubs.compliance.ComplianceServiceStubs;
import com.cryptoswap.exchange.test.stubs.custody.CustodyServiceStubs;
import com.cryptoswap.exchange.test.stubs.venue.VenueServiceStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The service listens on a port chosen at start-up, so suites of several services can run at the
// same time (ADR-0016). A subclass passes it in from @LocalServerPort, and the service's own client
// is built from it, so the public API is driven as a consumer drives it. venue-service,
// custody-service and compliance-service are stubs on the shared WireMock server, whose URL reaches
// the service at start-up; Temporal is the dev server in a container.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  protected final String serviceUrl;
  protected final ExchangeServiceClient exchangeServiceClient;
  protected final VenueServiceStubs venueService;
  protected final CustodyServiceStubs custodyService;
  protected final ComplianceServiceStubs complianceService;

  protected BusinessTest(int port, ObjectMapper objectMapper) {
    this.serviceUrl = "http://localhost:" + port;
    this.exchangeServiceClient = ExchangeServiceClients.create(serviceUrl);
    this.venueService = new VenueServiceStubs(objectMapper, WireMockHolder.server());
    this.custodyService = new CustodyServiceStubs(objectMapper, WireMockHolder.server());
    this.complianceService = new ComplianceServiceStubs(objectMapper, WireMockHolder.server());
  }

  @DynamicPropertySource
  static void calledServiceUrls(DynamicPropertyRegistry registry) {
    registry.add("application.clients.venue-service.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.custody-service.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.compliance.url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
