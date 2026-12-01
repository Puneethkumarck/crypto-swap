package com.cryptoswap.custody.domain.webhook;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.OUR_WEBHOOK_URL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.btcWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ethWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ourWebhook;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.webhook;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.AddWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

// The reconciliation against BitGo's wallet webhook routes, with the test profile's counts:
// BTC 2 on the Bitcoin wallet; ETH, USDT and USDC 12 on the Ethereum wallet.
class TransferWebhookServiceIntegrationTest extends FullContextIntegrationTest {

  private final TransferWebhookService service;
  private final BitGoStubs bitGo;

  @Autowired
  TransferWebhookServiceIntegrationTest(ObjectMapper objectMapper, TransferWebhookService service) {
    super(objectMapper);
    this.service = service;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldAddEachWalletsWebhooksOnceAndNothingOnASecondRun() {
    // given
    bitGo.stubListWebhooksReports(BTC_WEBHOOKS, List.of(List.of(), btcWebhooksNeeded()));
    bitGo.stubListWebhooksReports(ETH_WEBHOOKS, List.of(List.of(), ethWebhooksNeeded()));
    bitGo.stubAddingTheNeededWebhooks();
    service.reconcile();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS))
      .containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(bitGo.listWebhooksRequests(BTC_WEBHOOKS)).isEqualTo(2);
  }

  @Test
  void shouldReconcileTheOtherWalletAndListAgainAfterAFailedAdd() {
    // given (BitGo times out adding the Bitcoin wallet's webhook at 2; a later run lists it without
    // that webhook)
    bitGo.stubListWebhooksReports(BTC_WEBHOOKS, List.of(List.of(), List.of(ourWebhook(0, false))));
    bitGo.stubListWebhooksReports(ETH_WEBHOOKS, List.of(List.of(), ethWebhooksNeeded()));
    bitGo.stubAddingTheNeededWebhooks();
    bitGo.stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 2, false), HttpStatus.SERVICE_UNAVAILABLE);
    assertThatThrownBy(service::reconcile).isInstanceOf(TransferWebhookReconciliationException.class);
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    bitGo.stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 2, false));

    // when
    service.reconcile();

    // then
    assertThat(bitGo.listWebhooksRequests(BTC_WEBHOOKS)).isEqualTo(2);
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS)).containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false),
      new AddWebhookCall(BTC_WEBHOOKS, 2, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).hasSize(2);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportDriftAndAddOnlyWhatIsMissing(CapturedOutput output) {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of(ourWebhook(0, false), ourWebhook(6, false),
      webhook("transfer", "https://elsewhere.invalid/hook", 2, false, "active")));
    bitGo.stubListWebhooks(ETH_WEBHOOKS,
      List.of(ourWebhook(0, true), webhook("transfer", OUR_WEBHOOK_URL, 12, true, "suspended")));
    bitGo.stubAddingTheNeededWebhooks();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS)).containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(output.getAll())
      .containsPattern("WARN .*no Asset of the wallet needs; it is left in place coin=btc .* confirmations=6")
      .containsPattern("WARN .*cannot deliver every transfer .* coin=eth .* confirmations=12")
      .doesNotContainPattern("WARN .*confirmations=2");
  }
}
