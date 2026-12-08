package com.cryptoswap.compliance;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceClientAutoConfiguration;
import com.cryptoswap.compliance.client.DefaultComplianceServiceClient;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import com.cryptoswap.compliance.test.WireMockHolder;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import tools.jackson.databind.json.JsonMapper;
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

  protected final String serviceUrl;
  protected final ComplianceServiceClient client;
  protected final DiditStubs diditStubs = new DiditStubs(JsonMapper.builder().build(), WireMockHolder.server());

  protected BusinessTest(int port) {
    this.serviceUrl = "http://localhost:" + port;
    this.client = new DefaultComplianceServiceClient(DefaultComplianceServiceClient.feignClient(serviceUrl,
      ComplianceServiceClientAutoConfiguration.CONNECT_TIMEOUT, ComplianceServiceClientAutoConfiguration.READ_TIMEOUT));
  }

  @DynamicPropertySource
  static void vendorUrls(DynamicPropertyRegistry registry) {
    registry.add("application.clients.didit.url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  protected void resetStubs() {
    WireMockHolder.server().resetAll();
  }
}
