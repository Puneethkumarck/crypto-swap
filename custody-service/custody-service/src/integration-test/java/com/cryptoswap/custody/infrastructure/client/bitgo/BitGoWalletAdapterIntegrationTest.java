package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.BTC_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_HOLDING_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.suspendedWebhook;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.usableWebhook;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.webhookMissingTokens;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.OUR_WEBHOOK_URL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ourWebhook;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.webhook;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.WalletAccount;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.AddWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.RemoveWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.WebhooksCall;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

class BitGoWalletAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String REMOVED_ID = "b2c3d4e5f60718293a4b5c6d7e8f90a1";

  private final BitGoWalletAdapter adapter;
  private final BitGoStubs bitGo;

  @Autowired
  BitGoWalletAdapterIntegrationTest(ObjectMapper objectMapper, BitGoWalletAdapter adapter) {
    super(objectMapper);
    this.adapter = adapter;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldIssueABitcoinAddressFromTheBitcoinWallet() {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS);

    // when
    var address = adapter.issueDepositAddress(Asset.BTC);

    // then
    assertThat(address).isEqualTo(SOME_BTC_BECH32_ADDRESS);
  }

  @ParameterizedTest
  @EnumSource(value = Asset.class, names = {"ETH", "USDT_ERC20", "USDC_ERC20"})
  void shouldIssueEthereumNetworkAddressesFromTheEthereumWallet(Asset asset) {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);

    // when
    var address = adapter.issueDepositAddress(asset);

    // then
    assertThat(address).isEqualTo(SOME_ETH_ADDRESS);
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNAUTHORIZED", "NOT_FOUND"})
  void shouldReportARefusedIssueAsAClientFailure(HttpStatus status) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to issue an address for BTC");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"SERVICE_UNAVAILABLE", "TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportAFailedIssueAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not issue an address for BTC");
  }

  @Test
  void shouldReportABrokenConnectionAsAServerFailure() {
    // given
    bitGo.stubCreateAddressConnectionReset(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletServerException.class);
  }

  // The test profile's read timeout is 1 s.
  @Test
  void shouldReportATimeoutAsAServerFailure() {
    // given
    bitGo.stubCreateAddressAfter(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS, Duration.ofSeconds(3));

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not issue an address for BTC");
  }

  // ADR-0019: only a timeout, an unreachable vendor or a 5xx answers 503; a broken answer is a
  // sanitised 500.
  @ParameterizedTest
  @MethodSource("brokenAnswers")
  void shouldReportAnUnreadableIssueAnswerAsUnexpected(HttpStatus status, String body) {
    // given
    bitGo.stubCreateAddressAnswering(BTC_ADDRESS_CALL, status, body);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to an issue for BTC");
  }

  @ParameterizedTest
  @MethodSource("brokenAnswers")
  void shouldReportAnUnreadableCheckAnswerAsUnexpected(HttpStatus status, String body) {
    // given
    bitGo.stubVerifyAddressAnswering(BTC_COIN, SOME_BTC_BECH32_ADDRESS, status, body);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a check for BTC");
  }

  @Test
  void shouldReportAnAnswerWithoutAnAddressAsUnexpected() {
    // given
    bitGo.stubCreateAddressWithoutAddress(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: no address for BTC");
  }

  // ADR-0019: a 4xx refuses our own configuration, so BitGo's answer is logged at ERROR.
  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldLogARefusalWithBitGosAnswerAtError(CapturedOutput output) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, HttpStatus.NOT_FOUND);

    // when
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletClientException.class);

    // then
    assertThat(output.getAll())
      .containsPattern(
        "ERROR .*BitGo refused to issue an address asset=BTC coin=btc status=404 answer=.*wallet not found")
      .doesNotContain(BitGoStubs.ACCESS_TOKEN);
  }

  @Test
  void shouldKeepTheTokenOutOfAFailure() {
    // given no stub, so WireMock answers 404

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.ETH))
      .isInstanceOf(WalletClientException.class)
      .hasMessageNotContaining(BitGoStubs.ACCESS_TOKEN);
  }

  @ParameterizedTest
  @MethodSource("vendorAnswers")
  void shouldVerifyAnAddressWithTheVendor(Asset asset, String coin, String address, boolean vendorAnswer) {
    // given
    bitGo.stubVerifyAddress(coin, address, vendorAnswer);

    // when
    var valid = adapter.isValidAddress(asset, address);

    // then
    assertThat(valid).isEqualTo(vendorAnswer);
  }

  @Test
  void shouldReportARefusedCheckAsAClientFailure() {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, HttpStatus.BAD_REQUEST);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to verify an address for BTC");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"INTERNAL_SERVER_ERROR", "TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportAFailedCheckAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, status);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not verify an address for BTC");
  }

  @Test
  void shouldReportACheckWithoutAnAnswerAsUnexpected() {
    // given
    bitGo.stubVerifyAddressWithoutAnswer(BTC_COIN, SOME_BTC_BECH32_ADDRESS);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: no isValid for BTC");
  }

  @ParameterizedTest
  @MethodSource("walletsOfAssets")
  void shouldNameTheWalletThatHoldsAnAsset(Asset asset, WalletAccount expected) {
    // when
    var account = adapter.accountOf(asset);

    // then
    assertThat(account).isEqualTo(expected);
  }

  @Test
  void shouldListOnlyTheTransferWebhooksThatCallOurRoute() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of(
      ourWebhook(0, false),
      webhook("transfer", OUR_WEBHOOK_URL, null, false, "active"),
      ourWebhook(6, false),
      webhook("transfer", "https://elsewhere.invalid/hook", 2, false, "active"),
      webhook("pendingapproval", OUR_WEBHOOK_URL, 2, false, "active"),
      webhook("transfer", OUR_WEBHOOK_URL, 2, false, "suspended")));

    // when
    var webhooks = adapter.transferWebhooks(BTC_ACCOUNT);

    // then
    assertThat(webhooks)
      .containsExactly(usableWebhook(0), usableWebhook(0), usableWebhook(6), suspendedWebhook(2));
  }

  @Test
  void shouldTakeOurRouteSpelledAnotherWayAsOurs() {
    // given
    var spelledOtherwise = "HTTPS://Custody.Crypto-Swap.INVALID:443/webhooks/bitgo/transfers ";
    bitGo.stubListWebhooks(BTC_WEBHOOKS, List.of(webhook("transfer", spelledOtherwise, 2, false, "active")));

    // when
    var webhooks = adapter.transferWebhooks(BTC_ACCOUNT);

    // then
    assertThat(webhooks).containsExactly(
      new TransferWebhook(BitGoStubs.webhookId(2), spelledOtherwise, 2, TransferWebhook.Condition.USABLE));
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldSkipAnEmptyEntryAndOneOfOursWithoutAnId(CapturedOutput output) {
    // given
    bitGo.stubListWebhooksAnswering(BTC_WEBHOOKS, HttpStatus.OK, """
      {"webhooks": [null,
        {"type": "transfer", "url": "%1$s", "numConfirmations": 2, "state": "active"},
        {"id": "%2$s", "type": "transfer", "url": "%1$s", "numConfirmations": 0, "state": "active"}]}
      """.formatted(OUR_WEBHOOK_URL, BitGoStubs.webhookId(0)));

    // when
    var webhooks = adapter.transferWebhooks(BTC_ACCOUNT);

    // then
    assertThat(webhooks).containsExactly(usableWebhook(0));
    assertThat(output.getAll())
      .containsPattern("WARN .*BitGo listed an empty webhook; it is skipped coin=btc walletId=" + BTC_WALLET_ID)
      .containsPattern("WARN .*BitGo listed one of our transfer webhooks without an id; it is skipped coin=btc "
        + "walletId=" + BTC_WALLET_ID + " confirmations=2");
  }

  @Test
  void shouldCountAWebhookThatMissesTheTokensOfATokenWalletAsUnusable() {
    // given
    bitGo.stubListWebhooks(ETH_WEBHOOKS, List.of(ourWebhook(0, true), ourWebhook(12, false)));

    // when
    var webhooks = adapter.transferWebhooks(ETH_ACCOUNT);

    // then
    assertThat(webhooks).containsExactly(usableWebhook(0), webhookMissingTokens(12));
  }

  @ParameterizedTest
  @MethodSource("addedWebhooks")
  void shouldAddATransferWebhookCallingOurRoute(WalletAccount account, AddWebhookCall call) {
    // given
    bitGo.stubAddWebhook(call);

    // when
    adapter.addTransferWebhook(account, call.numConfirmations());

    // then
    assertThat(bitGo.addedWebhooks(call.wallet())).containsExactly(call);
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"SERVICE_UNAVAILABLE", "TOO_MANY_REQUESTS"})
  void shouldReportAFailedListingAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, status);

    // when / then
    assertThatThrownBy(() -> adapter.transferWebhooks(BTC_ACCOUNT))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not list the webhooks of wallet " + BTC_WALLET_ID);
  }

  @Test
  void shouldReportABrokenConnectionWhileListingAsAServerFailure() {
    // given
    bitGo.stubListWebhooksConnectionReset(BTC_WEBHOOKS);

    // when / then
    assertThatThrownBy(() -> adapter.transferWebhooks(BTC_ACCOUNT))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not list the webhooks of wallet " + BTC_WALLET_ID);
  }

  @Test
  void shouldReportARefusedListingAsAClientFailure() {
    // given
    bitGo.stubListWebhooks(BTC_WEBHOOKS, HttpStatus.UNAUTHORIZED);

    // when / then
    assertThatThrownBy(() -> adapter.transferWebhooks(BTC_ACCOUNT))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to list the webhooks of wallet " + BTC_WALLET_ID);
  }

  @ParameterizedTest
  @MethodSource("brokenAnswers")
  void shouldReportAnUnreadableListingAsUnexpected(HttpStatus status, String body) {
    // given
    bitGo.stubListWebhooksAnswering(BTC_WEBHOOKS, status, body);

    // when / then
    assertThatThrownBy(() -> adapter.transferWebhooks(BTC_ACCOUNT))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a webhook listing of "
        + "wallet " + BTC_WALLET_ID);
  }

  @Test
  void shouldReportAListingWithoutWebhooksAsUnexpected() {
    // given
    bitGo.stubListWebhooksAnswering(BTC_WEBHOOKS, HttpStatus.OK, "{}");

    // when / then
    assertThatThrownBy(() -> adapter.transferWebhooks(BTC_ACCOUNT))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: no webhooks for wallet " + BTC_WALLET_ID);
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_GATEWAY", "I_AM_A_TEAPOT"})
  void shouldReportAFailedAddAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 2, false), status);

    // when / then
    assertThatThrownBy(() -> adapter.addTransferWebhook(BTC_ACCOUNT, 2))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not add a webhook to wallet " + BTC_WALLET_ID);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportARefusedAddAsAClientFailureWithBitGosAnswer(CapturedOutput output) {
    // given
    bitGo.stubAddWebhook(new AddWebhookCall(BTC_WEBHOOKS, 2, false), HttpStatus.BAD_REQUEST);

    // when
    var thrown = catchThrowable(() -> adapter.addTransferWebhook(BTC_ACCOUNT, 2));

    // then
    assertThat(thrown).isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to add a webhook to wallet " + BTC_WALLET_ID);
    assertThat(output.getAll())
      .containsPattern("ERROR .*BitGo refused to add a webhook coin=btc walletId=" + BTC_WALLET_ID
        + " confirmations=2 status=400 answer=.*invalid webhook")
      .doesNotContain(BitGoStubs.ACCESS_TOKEN);
  }

  @Test
  void shouldReportAnUnreadableAddAnswerAsUnexpected() {
    // given
    bitGo.stubAddWebhookAnswering(new AddWebhookCall(BTC_WEBHOOKS, 2, false), HttpStatus.NOT_MODIFIED, "");

    // when / then
    assertThatThrownBy(() -> adapter.addTransferWebhook(BTC_ACCOUNT, 2))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a new webhook of wallet "
        + BTC_WALLET_ID);
  }

  @ParameterizedTest
  @MethodSource("removedWebhooks")
  void shouldRemoveAWebhookByItsId(WalletAccount account, WebhooksCall wallet) {
    // given
    var suspended = new TransferWebhook(REMOVED_ID, OUR_WEBHOOK_URL, 12, TransferWebhook.Condition.SUSPENDED);
    bitGo.stubRemoveWebhook(new RemoveWebhookCall(wallet, REMOVED_ID, OUR_WEBHOOK_URL));

    // when
    adapter.removeTransferWebhook(account, suspended);

    // then
    assertThat(bitGo.removedWebhooks(wallet)).containsExactly(REMOVED_ID);
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"SERVICE_UNAVAILABLE", "TOO_MANY_REQUESTS"})
  void shouldReportAFailedRemovalAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubRemoveWebhook(new RemoveWebhookCall(BTC_WEBHOOKS, REMOVED_ID, OUR_WEBHOOK_URL), status);

    // when / then
    assertThatThrownBy(() -> adapter.removeTransferWebhook(BTC_ACCOUNT, suspendedWebhookToRemove()))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not remove a webhook from wallet " + BTC_WALLET_ID);
  }

  @Test
  void shouldReportARefusedRemovalAsAClientFailure() {
    // given
    bitGo.stubRemoveWebhook(new RemoveWebhookCall(BTC_WEBHOOKS, REMOVED_ID, OUR_WEBHOOK_URL), HttpStatus.NOT_FOUND);

    // when / then
    assertThatThrownBy(() -> adapter.removeTransferWebhook(BTC_ACCOUNT, suspendedWebhookToRemove()))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to remove a webhook from wallet " + BTC_WALLET_ID);
  }

  @Test
  void shouldReportAnUnreadableRemovalAnswerAsUnexpected() {
    // given
    bitGo.stubRemoveWebhookAnswering(new RemoveWebhookCall(BTC_WEBHOOKS, REMOVED_ID, OUR_WEBHOOK_URL),
      HttpStatus.NOT_MODIFIED, "");

    // when / then
    assertThatThrownBy(() -> adapter.removeTransferWebhook(BTC_ACCOUNT, suspendedWebhookToRemove()))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a webhook removal of "
        + "wallet " + BTC_WALLET_ID);
  }

  private static TransferWebhook suspendedWebhookToRemove() {
    return new TransferWebhook(REMOVED_ID, OUR_WEBHOOK_URL, 2, TransferWebhook.Condition.SUSPENDED);
  }

  private static Stream<Arguments> removedWebhooks() {
    return Stream.of(Arguments.of(BTC_ACCOUNT, BTC_WEBHOOKS), Arguments.of(ETH_ACCOUNT, ETH_WEBHOOKS));
  }

  private static Stream<Arguments> walletsOfAssets() {
    return Stream.of(
      Arguments.of(Asset.BTC, BTC_ACCOUNT),
      Arguments.of(Asset.ETH, ETH_ACCOUNT),
      Arguments.of(Asset.USDT_ERC20, ETH_ACCOUNT),
      Arguments.of(Asset.USDC_ERC20, ETH_ACCOUNT));
  }

  private static Stream<Arguments> addedWebhooks() {
    return Stream.of(
      Arguments.of(BTC_ACCOUNT, new AddWebhookCall(BTC_WEBHOOKS, 2, false)),
      Arguments.of(ETH_ACCOUNT, new AddWebhookCall(ETH_WEBHOOKS, 0, true)),
      Arguments.of(ETH_HOLDING_ACCOUNT, new AddWebhookCall(ETH_HOLDING_WEBHOOKS, 0, true)));
  }

  private static Stream<Arguments> brokenAnswers() {
    return Stream.of(
      Arguments.of(HttpStatus.OK, "<html>not json</html>"),
      Arguments.of(HttpStatus.OK, "{\"address\": "),
      Arguments.of(HttpStatus.NOT_MODIFIED, ""));
  }

  private static Stream<Arguments> vendorAnswers() {
    return Stream.of(
      Arguments.of(Asset.USDT_ERC20, ETH_COIN, SOME_ETH_ADDRESS, true),
      Arguments.of(Asset.BTC, BTC_COIN, SOME_BTC_BECH32_ADDRESS, false));
  }
}
