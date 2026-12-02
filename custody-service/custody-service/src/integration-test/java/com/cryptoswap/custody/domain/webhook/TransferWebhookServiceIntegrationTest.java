package com.cryptoswap.custody.domain.webhook;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.OUR_WEBHOOK_URL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.btcWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ethWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ourWebhook;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.webhook;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.AddWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.RemoveWebhookCall;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

// The reconciliation against BitGo's wallet webhook routes, with the test profile's counts:
// BTC 2 on the Bitcoin wallet; ETH, USDT and USDC 12 on the Ethereum wallet, whose webhooks are
// listed with allTokens=true (the stubs answer only then).
class TransferWebhookServiceIntegrationTest extends FullContextIntegrationTest {

  private static final String SUSPENDED_ID = "c3d4e5f60718293a4b5c6d7e8f90a1b2";

  private final TransferWebhookService service;
  private final BitGoStubs bitGo;

  @Autowired
  TransferWebhookServiceIntegrationTest(ObjectMapper objectMapper, TransferWebhookService service) {
    super(objectMapper);
    this.service = service;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  // The holding wallets have their webhook, unless a test lists them again.
  @BeforeEach
  void holdingWalletsHaveTheirWebhooks() {
    bitGo.stubHoldingWalletsWithTheirWebhooks();
  }

  @Test
  void shouldAddEachHoldingWalletsWebhookAtFirstSight() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, btcWebhooksNeeded());
    bitGo.stubListWebhooks(ETH_WEBHOOKS, ethWebhooksNeeded());
    bitGo.stubListWebhooks(BTC_HOLDING_WEBHOOKS, List.of());
    bitGo.stubListWebhooks(ETH_HOLDING_WEBHOOKS, List.of());
    bitGo.stubAddingTheNeededWebhooks();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_HOLDING_WEBHOOKS)).containsExactly(
      new AddWebhookCall(BTC_HOLDING_WEBHOOKS, 0, false));
    assertThat(bitGo.addedWebhooks(ETH_HOLDING_WEBHOOKS)).containsExactly(
      new AddWebhookCall(ETH_HOLDING_WEBHOOKS, 0, true));
  }

  @Test
  void shouldAddEachWalletsWebhooks() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of());
    bitGo.stubListWebhooks(ETH_WEBHOOKS, List.of());
    bitGo.stubAddingTheNeededWebhooks();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS))
      .containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
  }

  @Test
  void shouldAddNothingWhenEveryWalletHasItsWebhooks() {
    // given (as BitGo lists them after a run that added them)
    bitGo.stubListWebhooks(BTC_WEBHOOKS, btcWebhooksNeeded());
    bitGo.stubListWebhooks(ETH_WEBHOOKS, ethWebhooksNeeded());

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS)).isEmpty();
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).isEmpty();
  }

  @Test
  void shouldReconcileTheOtherThresholdsAndWalletsWhenAnAddFails() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of());
    bitGo.stubListWebhooks(ETH_WEBHOOKS, List.of());
    bitGo.stubAddingTheNeededWebhooks();
    bitGo.stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 0, false), HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var thrown = catchThrowable(() -> service.reconcile());

    // then
    assertThat(thrown).isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessage("1 call(s) to reconcile the transfer webhooks failed: [The custody vendor could not add a "
        + "webhook to wallet " + BTC_WALLET_ID + "]");
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS))
      .containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
  }

  @Test
  void shouldAddOnlyWhatIsStillMissingAfterAnEarlierRunsFailedAdd() {
    // given (an earlier run added the Bitcoin wallet's webhook at 2, and its add at 0 failed)
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of(ourWebhook(2, false)));
    bitGo.stubListWebhooks(ETH_WEBHOOKS, ethWebhooksNeeded());
    bitGo.stubAddingTheNeededWebhooks();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS)).containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).isEmpty();
  }

  @Test
  void shouldReplaceASuspendedWebhookAndRemoveIt() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, btcWebhooksNeeded());
    bitGo.stubListWebhooks(ETH_WEBHOOKS,
      List.of(ourWebhook(0, true), webhook(SUSPENDED_ID, "transfer", OUR_WEBHOOK_URL, 12, true, "suspended")));
    bitGo.stubAddingTheNeededWebhooks();
    bitGo.stubRemoveWebhook(new RemoveWebhookCall(ETH_WEBHOOKS, SUSPENDED_ID, OUR_WEBHOOK_URL));

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(bitGo.removedWebhooks(ETH_WEBHOOKS)).containsExactly(SUSPENDED_ID);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportDriftAndAddOnlyWhatIsMissing(CapturedOutput output) {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of(ourWebhook(0, false), ourWebhook(6, false),
      webhook("transfer", "https://elsewhere.invalid/hook", 2, false, "active")));
    bitGo.stubListWebhooks(ETH_WEBHOOKS, List.of(ourWebhook(0, true), ourWebhook(12, false)));
    bitGo.stubAddingTheNeededWebhooks();

    // when
    service.reconcile();

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS)).containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS)).containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(bitGo.removedWebhooks(BTC_WEBHOOKS)).isEmpty();
    assertThat(bitGo.removedWebhooks(ETH_WEBHOOKS)).isEmpty();
    assertThat(output.getAll())
      .containsPattern("WARN .*no Asset of the wallet needs; it is left in place coin=btc .* confirmations=6")
      .containsPattern("WARN .*misses the wallet's token transfers; another is added .* coin=eth .* confirmations=12")
      .doesNotContainPattern("WARN .*confirmations=2");
  }
}
