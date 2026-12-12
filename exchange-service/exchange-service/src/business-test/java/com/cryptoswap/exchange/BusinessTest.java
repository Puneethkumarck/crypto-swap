package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_RECIPIENT;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_REFUND;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.valid;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.client.ExchangeServiceClient;
import com.cryptoswap.exchange.client.ExchangeServiceClients;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.exchange.test.WireMockHolder;
import com.cryptoswap.exchange.test.stubs.compliance.ComplianceServiceStubs;
import com.cryptoswap.exchange.test.stubs.custody.CustodyServiceStubs;
import com.cryptoswap.exchange.test.stubs.ledger.LedgerServiceStubs;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkStubs;
import com.cryptoswap.exchange.test.stubs.venue.VenueServiceStubs;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  private static final Pattern EMAILED_SECRET = Pattern.compile("#secret=([A-Za-z0-9_-]{43})");

  protected final String serviceUrl;
  protected final ExchangeServiceClient exchangeServiceClient;
  protected final VenueServiceStubs venueService;
  protected final CustodyServiceStubs custodyService;
  protected final ComplianceServiceStubs complianceService;
  protected final LedgerServiceStubs ledgerService;
  protected final PostmarkStubs postmark;

  protected BusinessTest(int port, ObjectMapper objectMapper) {
    this.serviceUrl = "http://localhost:" + port;
    this.exchangeServiceClient = ExchangeServiceClients.create(serviceUrl);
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

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
    postmark.stubAnySend();
  }

  protected String emailedActionToken(UUID exchangeId, String subject) {
    var email = await().atMost(Duration.ofSeconds(30)).until(() -> postmark.sentAbout(exchangeId).stream()
      .filter(sent -> sent.subject().equals(subject)).findFirst(), Optional::isPresent).orElseThrow();
    var link = EMAILED_SECRET.matcher(email.textBody());
    assertThat(link.find()).as("the notice's link carries an action token").isTrue();
    return link.group(1);
  }

  protected void givenEveryCheckPasses() {
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
      SOME_REFUND_ADDRESS, Decision.PROCEED);
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
  }

  protected void givenTheVenueGivesItsFundingAddress() {
    venueService.stubFundingAddress(new FundingAddressResponse(com.cryptoswap.venue.api.model.Asset.BTC,
      SOME_FUNDING_ADDRESS));
  }
}
