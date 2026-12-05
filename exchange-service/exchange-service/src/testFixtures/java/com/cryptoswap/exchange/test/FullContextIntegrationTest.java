package com.cryptoswap.exchange.test;

import com.cryptoswap.exchange.test.stubs.compliance.ComplianceServiceStubs;
import com.cryptoswap.exchange.test.stubs.custody.CustodyServiceStubs;
import com.cryptoswap.exchange.test.stubs.ledger.LedgerServiceStubs;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkStubs;
import com.cryptoswap.exchange.test.stubs.venue.VenueServiceStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The whole service on MySQL, Kafka and Temporal containers, with venue-service, custody-service,
// compliance-service and ledger-service stubs on the shared WireMock server (ADR-0016).
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;
  protected final VenueServiceStubs venueService;
  protected final CustodyServiceStubs custodyService;
  protected final ComplianceServiceStubs complianceService;
  protected final LedgerServiceStubs ledgerService;
  protected final PostmarkStubs postmark;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
    this.venueService = new VenueServiceStubs(objectMapper, WireMockHolder.server());
    this.custodyService = new CustodyServiceStubs(objectMapper, WireMockHolder.server());
    this.complianceService = new ComplianceServiceStubs(objectMapper, WireMockHolder.server());
    this.ledgerService = new LedgerServiceStubs(objectMapper, WireMockHolder.server());
    this.postmark = new PostmarkStubs(objectMapper, WireMockHolder.server());
  }

  @DynamicPropertySource
  static void calledServiceUrls(DynamicPropertyRegistry registry) {
    registry.add("application.clients.venue-service.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.custody-service.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.compliance.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.ledger.url", () -> WireMockHolder.server().baseUrl());
    registry.add("application.clients.postmark.url", () -> WireMockHolder.server().baseUrl());
  }

  // Postmark takes any notice, so an Exchange a test takes through a notified Status is emailed (#41); a test
  // stubs a send of its own to answer otherwise.
  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
    postmark.stubAnySend();
  }
}
