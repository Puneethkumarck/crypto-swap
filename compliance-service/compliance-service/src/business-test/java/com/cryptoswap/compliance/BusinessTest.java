package com.cryptoswap.compliance;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.compliance.test.TestCallerAdmission;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import com.cryptoswap.compliance.test.WireMockHolder;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The service listens on a port chosen at start-up, so suites of several services can run
// at the same time (ADR-0016). A subclass passes it in from @LocalServerPort. Didit is a stub on
// the shared WireMock server, whose URL reaches the service at start-up.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import({TestcontainersConfiguration.class, TestCallerAdmission.class})
public abstract class BusinessTest {

  protected final String serviceUrl;
  protected final DiditStubs diditStubs = new DiditStubs(WireMockHolder.server());

  protected BusinessTest(int port) {
    this.serviceUrl = "http://localhost:" + port;
  }

  @DynamicPropertySource
  static void vendorUrls(DynamicPropertyRegistry registry) {
    registry.add("application.didit.base-url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
