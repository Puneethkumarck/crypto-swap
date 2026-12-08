package com.cryptoswap.venue;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.venue.client.VenueServiceClient;
import com.cryptoswap.venue.client.VenueServiceClients;
import com.cryptoswap.venue.test.TestcontainersConfiguration;
import com.cryptoswap.venue.test.WireMockHolder;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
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

  protected final String serviceUrl;
  protected final VenueServiceClient venueServiceClient;

  protected BusinessTest(int port, ApplicationContext context) {
    this.serviceUrl = "http://localhost:" + port;
    this.venueServiceClient = VenueServiceClients.create(context, serviceUrl);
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
