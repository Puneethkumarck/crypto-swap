package com.cryptoswap.custody;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.SIGNATURE_HEADER;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.custody.client.CustodyServiceFeignClient;
import com.cryptoswap.custody.client.DefaultCustodyServiceClient;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoTransferResponse;
import com.cryptoswap.custody.test.TestcontainersConfiguration;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import feign.FeignException;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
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

  // Delivers a webhook to the BitGo route as BitGo does, signed when signature is not null; the
  // status it is answered with.
  protected int deliverWebhook(String body, String signature) throws IOException, InterruptedException {
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + "/webhooks/bitgo/transfers"))
      .POST(BodyPublishers.ofString(body))
      .header("Content-Type", "application/json");
    if (signature != null) {
      request.header(SIGNATURE_HEADER, signature);
    }
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request.build(), BodyHandlers.discarding()).statusCode();
    }
  }

  // Delivers BitGo's signed webhook about a transfer of the wallet that BitGo's API then reports as
  // given; the status it was answered with.
  protected int webhookReports(BitGoTransferResponse transfer) throws IOException, InterruptedException {
    bitGo.stubGetTransfer(new GetTransferCall(transfer.coin(), transfer.wallet(), transfer.id()), transfer);
    var webhook = transferNotification(transfer.wallet(), transfer.coin(), transfer.id(), transfer.txid(),
      transfer.state());
    return deliverWebhook(webhook, sign(webhook));
  }
}
