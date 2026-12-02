package com.cryptoswap.custody.domain.webhook;

import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.BTC_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.BTC_HOLDING_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_HOLDING_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.TEST_THRESHOLDS;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.suspendedWebhook;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.usableWebhook;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.webhookMissingTokens;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class TransferWebhookServiceTest {

  private static final String BTC_WALLET = BTC_ACCOUNT.walletId();
  private static final String ETH_WALLET = ETH_ACCOUNT.walletId();

  @Mock
  private Wallet wallet;

  private TransferWebhookService service;

  @BeforeEach
  void setUp() {
    service = new TransferWebhookService(wallet, TEST_THRESHOLDS);
  }

  // The holding wallets already have their webhook at first sight, unless a test lists them again.
  private void givenTheTestWallets() {
    givenTheTestAccounts();
    given(wallet.transferWebhooks(BTC_HOLDING_ACCOUNT)).willReturn(List.of(usableWebhook(0)));
    given(wallet.transferWebhooks(ETH_HOLDING_ACCOUNT)).willReturn(List.of(usableWebhook(0)));
  }

  private void givenTheTestAccounts() {
    given(wallet.accountOf(Asset.BTC)).willReturn(BTC_ACCOUNT);
    given(wallet.accountOf(Asset.ETH)).willReturn(ETH_ACCOUNT);
    given(wallet.accountOf(Asset.USDT_ERC20)).willReturn(ETH_ACCOUNT);
    given(wallet.accountOf(Asset.USDC_ERC20)).willReturn(ETH_ACCOUNT);
    given(wallet.holdingAccountOf(Asset.BTC)).willReturn(BTC_HOLDING_ACCOUNT);
    given(wallet.holdingAccountOf(Asset.ETH)).willReturn(ETH_HOLDING_ACCOUNT);
    given(wallet.holdingAccountOf(Asset.USDT_ERC20)).willReturn(ETH_HOLDING_ACCOUNT);
    given(wallet.holdingAccountOf(Asset.USDC_ERC20)).willReturn(ETH_HOLDING_ACCOUNT);
  }

  @Test
  void shouldAddOneWebhookAtFirstSightToEachHoldingWallet() {
    // given
    givenTheTestAccounts();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));
    given(wallet.transferWebhooks(BTC_HOLDING_ACCOUNT)).willReturn(List.of());
    given(wallet.transferWebhooks(ETH_HOLDING_ACCOUNT)).willReturn(List.of());

    // when
    service.reconcile();

    // then
    then(wallet).should(times(1)).addTransferWebhook(BTC_HOLDING_ACCOUNT, 0);
    then(wallet).should(times(1)).addTransferWebhook(ETH_HOLDING_ACCOUNT, 0);
    then(wallet).should(times(1)).transferWebhooks(ETH_HOLDING_ACCOUNT);
    then(wallet).should(never()).addTransferWebhook(ETH_HOLDING_ACCOUNT, 12);
    then(wallet).should(never()).addTransferWebhook(BTC_HOLDING_ACCOUNT, 2);
  }

  @Test
  void shouldAddAWebhookAtFirstSightAndAtTheRequiredCountToEachWallet() {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of());
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of());

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 0);
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 2);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should(times(1)).transferWebhooks(ETH_ACCOUNT);
  }

  @Test
  void shouldAddEachThresholdOfAssetsSharingAWalletOnce() {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of());

    // when
    service.reconcile();

    // then
    then(wallet).should(times(1)).addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should(times(1)).addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 0);
  }

  @Test
  void shouldNeedEveryDifferentCountOfAssetsSharingAWallet() {
    // given
    var thresholds = new ConfirmationThresholds(
      Map.of(Asset.BTC, 1, Asset.ETH, 12, Asset.USDT_ERC20, 20, Asset.USDC_ERC20, 12));
    var shared = new TransferWebhookService(wallet, thresholds);
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(1)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0)));

    // when
    shared.reconcile();

    // then
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 20);
    then(wallet).should(never()).addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 0);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 1);
  }

  @Test
  void shouldAddNothingWhenEveryNeededWebhookExists(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(2), usableWebhook(0)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().transferWebhooks(BTC_ACCOUNT);
    then(wallet).should().transferWebhooks(ETH_ACCOUNT);
    then(wallet).should().transferWebhooks(BTC_HOLDING_ACCOUNT);
    then(wallet).should().transferWebhooks(ETH_HOLDING_ACCOUNT);
    then(wallet).shouldHaveNoMoreInteractions();
    assertThat(output.getOut()).doesNotContain("WARN");
  }

  @Test
  void shouldReportAWebhookAtAThresholdNoLongerNeededAndLeaveIt(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT))
      .willReturn(List.of(usableWebhook(0), usableWebhook(6), suspendedWebhook(7)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 2);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 0);
    then(wallet).should(never()).removeTransferWebhook(any(), any());
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us at confirmations no Asset of the wallet needs; it is left in place "
        + "coin=btc walletId=0123456789abcdef0123456789abcdef confirmations=6");
  }

  @Test
  void shouldReplaceASuspendedWebhookAndThenRemoveIt(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), suspendedWebhook(12)));

    // when
    service.reconcile();

    // then
    var inOrder = inOrder(wallet);
    inOrder.verify(wallet).addTransferWebhook(ETH_ACCOUNT, 12);
    inOrder.verify(wallet).removeTransferWebhook(ETH_ACCOUNT, suspendedWebhook(12));
    then(wallet).should(never()).addTransferWebhook(ETH_ACCOUNT, 0);
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us but the custody vendor suspended it; it is removed once a usable one at its "
        + "confirmations is in place coin=eth walletId=fedcba9876543210fedcba9876543210 confirmations=12");
  }

  @Test
  void shouldRemoveASuspendedWebhookBesideAUsableOneAndAddNothing() {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT))
      .willReturn(List.of(usableWebhook(0), suspendedWebhook(12), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().removeTransferWebhook(ETH_ACCOUNT, suspendedWebhook(12));
    then(wallet).should(never()).addTransferWebhook(any(), anyInt());
  }

  @Test
  void shouldKeepASuspendedWebhookWhoseReplacementCouldNotBeAdded() {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), suspendedWebhook(12)));
    willThrow(WalletServerException.whileAddingWebhook(ETH_WALLET, new IOException("reset")))
      .given(wallet).addTransferWebhook(ETH_ACCOUNT, 12);

    // when
    var thrown = catchThrowable(() -> service.reconcile());

    // then
    assertThat(thrown).isInstanceOf(TransferWebhookReconciliationException.class);
    then(wallet).should(never()).removeTransferWebhook(any(), any());
  }

  @Test
  void shouldReportAWebhookMissingTokensAndAddAnotherAtItsThreshold(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), webhookMissingTokens(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should(never()).removeTransferWebhook(any(), any());
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us but misses the wallet's token transfers; another is added and it is left in "
        + "place coin=eth walletId=fedcba9876543210fedcba9876543210 confirmations=12");
  }

  @Test
  void shouldReportAWebhookMissingTokensBesideAUsableOneAndAddNothing(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT))
      .willReturn(List.of(usableWebhook(0), webhookMissingTokens(12), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should(never()).addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should(never()).removeTransferWebhook(any(), any());
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us but misses the wallet's token transfers; a usable one at the same "
        + "confirmations is in place, so none is added and it is left in place coin=eth "
        + "walletId=fedcba9876543210fedcba9876543210 confirmations=12")
      .doesNotContain("another is added");
  }

  @Test
  void shouldReconcileTheNextWalletWhenOneFailsAndReportTheRunFailed() {
    // given
    givenTheTestWallets();
    var failure = WalletServerException.whileListingWebhooks(BTC_WALLET, new IOException("reset"));
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willThrow(failure);
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of());

    // when
    var thrown = catchThrowable(() -> service.reconcile());

    // then
    assertThat(thrown).isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessage("1 call(s) to reconcile the transfer webhooks failed: [The custody vendor could not list the "
        + "webhooks of wallet " + BTC_WALLET + "]");
    assertThat(thrown.getSuppressed()).containsExactly(failure);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
  }

  @Test
  void shouldTryTheWalletsOtherThresholdsWhenAnAddFails() {
    // given
    givenTheTestWallets();
    var failure = WalletServerException.whileAddingWebhook(BTC_WALLET, new IOException("reset"));
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of());
    willThrow(failure).given(wallet).addTransferWebhook(BTC_ACCOUNT, 0);
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));

    // when
    var thrown = catchThrowable(() -> service.reconcile());

    // then
    assertThat(thrown).isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessage("1 call(s) to reconcile the transfer webhooks failed: [The custody vendor could not add a "
        + "webhook to wallet " + BTC_WALLET + "]");
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 2);
  }

  @Test
  void shouldRecordEveryCallThatFails() {
    // given
    givenTheTestWallets();
    var btcFailure = WalletClientException.whileListingWebhooks(BTC_WALLET, new IOException("401"));
    var ethFailure = WalletResponseException.unexpectedResponse("no webhooks for wallet " + ETH_WALLET);
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willThrow(btcFailure);
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willThrow(ethFailure);

    // when
    var thrown = catchThrowable(() -> service.reconcile());

    // then
    assertThat(thrown).isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessage("2 call(s) to reconcile the transfer webhooks failed: [The custody vendor refused to list the "
        + "webhooks of wallet " + BTC_WALLET + ", The custody vendor sent an unexpected response: no webhooks for "
        + "wallet " + ETH_WALLET + "]");
    assertThat(thrown.getSuppressed()).containsExactly(btcFailure, ethFailure);
  }

  @Test
  void shouldAddOnlyWhatIsStillMissingAfterAnEarlierRunsFailedAdd() {
    // given (an earlier run added the Bitcoin wallet's webhook at 0, and its add at 2 failed)
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 2);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 0);
  }
}
