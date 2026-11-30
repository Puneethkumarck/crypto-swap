package com.cryptoswap.compliance;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

// The service listens on a port chosen at start-up, so suites of several services can run
// at the same time (ADR-0016). A subclass passes it in from @LocalServerPort.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  protected final String serviceUrl;

  protected BusinessTest(int port) {
    this.serviceUrl = "http://localhost:" + port;
  }
}
