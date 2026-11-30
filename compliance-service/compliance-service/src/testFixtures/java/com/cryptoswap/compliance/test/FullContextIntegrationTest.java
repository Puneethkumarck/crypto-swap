package com.cryptoswap.compliance.test;

import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestCallerAdmission.class})
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;
  protected final DiditStubs diditStubs = new DiditStubs(WireMockHolder.server());

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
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
