package com.cryptoswap.custody;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.custody.client.CustodyServiceFeignClient;
import com.cryptoswap.custody.client.DefaultCustodyServiceClient;
import com.cryptoswap.custody.test.TestcontainersConfiguration;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import feign.FeignException;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The service listens on a port chosen at start-up, so suites of several services can run at
// the same time (ADR-0016). A subclass passes it in from @LocalServerPort, and the tests call
// the service through its own client, built for that port the way a consumer's is.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  protected final String serviceUrl;
  protected final ObjectMapper objectMapper;
  protected final CustodyServiceClient custodyService;
  protected final BitGoStubs bitGo;

  protected BusinessTest(int port, ApplicationContext context, ObjectMapper objectMapper) {
    this.serviceUrl = "http://localhost:" + port;
    this.objectMapper = objectMapper;
    this.custodyService = new DefaultCustodyServiceClient(new FeignClientBuilder(context)
      .forType(CustodyServiceFeignClient.class, "custody-service-under-test")
      .url(serviceUrl)
      .build());
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @DynamicPropertySource
  static void stubbedClients(DynamicPropertyRegistry registry) {
    registry.add("application.clients.bitgo.url", WireMockHolder::baseUrl);
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }

  protected ApiError apiErrorOf(FeignException refusal) {
    return objectMapper.readValue(refusal.contentUTF8(), ApiError.class);
  }
}
