package com.cryptoswap.custody.application.job;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

// BitGo's webhook routes stay down: the service still starts and serves, and the first run that
// fails raises the alert gauge.
@TestPropertySource(properties = {
  "application.schedule.transfer-webhook-reconciliation.enabled=true",
  "application.schedule.transfer-webhook-reconciliation.initial-delay=PT0.2S",
  "application.schedule.transfer-webhook-reconciliation.fixed-delay=PT0.2S"})
@ExtendWith(OutputCaptureExtension.class)
class TransferWebhookReconciliationJobFailureBusinessTest extends BusinessTest {

  private final MeterRegistry meterRegistry;

  @Autowired
  TransferWebhookReconciliationJobFailureBusinessTest(@LocalServerPort int port, ApplicationContext context,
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
    bitGo.stubListWebhooks(BTC_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
  }

  @Test
  void shouldServeRequestsAndRaiseTheAlertWhenBitGoStaysDown(CapturedOutput output) {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(BTC_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubVerifyAddress(ETH_COIN, SOME_ETH_ADDRESS, true);

    // when
    var validation = custodyService.validateAddress(new ValidateAddressRequest(AssetCode.ETH, SOME_ETH_ADDRESS));

    // then
    assertThat(validation).isEqualTo(new AddressValidationResponse(AssetCode.ETH, SOME_ETH_ADDRESS, true, null, null));
    // A run sets the gauge when it starts and logs once it has tried every wallet.
    await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
      assertThat(meterRegistry.get(TransferWebhookReconciliationJob.FAILED).gauge().value()).isEqualTo(1.0);
      assertThat(output.getAll())
        .containsPattern("ERROR .*Reconciling the transfer webhooks failed; deposits may go unreported until a run "
          + "succeeds");
    });
  }
}
