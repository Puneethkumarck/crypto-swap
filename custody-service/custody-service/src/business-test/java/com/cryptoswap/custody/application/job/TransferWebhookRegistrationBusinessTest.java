package com.cryptoswap.custody.application.job;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.AddWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

// The registration runs once this test's context has started. BitGo is down then: the static
// stub below is in place before the context, and an attempt after the base class resets WireMock
// gets its 404, which fails it too. The test then lets BitGo recover.
@TestPropertySource(properties = {
  "application.transfer-webhooks.registration.enabled=true",
  "application.transfer-webhooks.registration.max-attempts=50",
  "application.transfer-webhooks.registration.initial-backoff=200ms",
  "application.transfer-webhooks.registration.max-backoff=200ms"})
class TransferWebhookRegistrationBusinessTest extends BusinessTest {

  private final MeterRegistry meterRegistry;

  @Autowired
  TransferWebhookRegistrationBusinessTest(@LocalServerPort int port, ApplicationContext context,
    ObjectMapper objectMapper, MeterRegistry meterRegistry) {
    super(port, context, objectMapper);
    this.meterRegistry = meterRegistry;
  }

  @BeforeAll
  static void bitGoIsDownWhenTheServiceStarts() {
    WireMockHolder.server().resetAll();
    var bitGo = new BitGoStubs(JsonMapper.builder().build(), WireMockHolder.server());
    bitGo.stubListWebhooks(BTC_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
  }

  @Test
  void shouldRegisterEachWalletsTransferWebhooksOnceBitGoRecovers() {
    // given (the Bitcoin wallet is listed first, so stubbing its listing last keeps an attempt from
    // adding anything before every stub is in place)
    bitGo.stubAddingTheNeededWebhooks();
    bitGo.stubListWebhooks(ETH_WEBHOOKS, List.of());
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of());

    // when
    await().atMost(Duration.ofSeconds(10))
      .untilAsserted(() -> assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).hasSize(2));

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS))
      .containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(meterRegistry.get(TransferWebhookRegistration.FAILED).gauge().value()).isZero();
  }
}
