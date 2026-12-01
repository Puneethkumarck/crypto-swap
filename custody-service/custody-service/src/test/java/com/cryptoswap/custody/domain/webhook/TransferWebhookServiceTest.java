package com.cryptoswap.custody.domain.webhook;

import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.BTC_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_ACCOUNT;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.TEST_THRESHOLDS;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.unusableWebhook;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.usableWebhook;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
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

  @Mock
  private Wallet wallet;

  private TransferWebhookService service;

  @BeforeEach
  void setUp() {
    service = new TransferWebhookService(wallet, TEST_THRESHOLDS);
  }

  private void givenTheTestWallets() {
    given(wallet.accountOf(Asset.BTC)).willReturn(BTC_ACCOUNT);
    given(wallet.accountOf(Asset.ETH)).willReturn(ETH_ACCOUNT);
    given(wallet.accountOf(Asset.USDT_ERC20)).willReturn(ETH_ACCOUNT);
    given(wallet.accountOf(Asset.USDC_ERC20)).willReturn(ETH_ACCOUNT);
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
    then(wallet).shouldHaveNoMoreInteractions();
    assertThat(output.getOut()).doesNotContain("WARN");
  }

  @Test
  void shouldReportAWebhookAtAThresholdNoLongerNeededAndLeaveIt(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(6)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(BTC_ACCOUNT, 2);
    then(wallet).should(never()).addTransferWebhook(BTC_ACCOUNT, 0);
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us at confirmations no Asset of the wallet needs; it is left in place "
        + "coin=btc walletId=0123456789abcdef0123456789abcdef confirmations=6");
  }

  @Test
  void shouldReportAnUnusableWebhookAndAddAnotherAtItsThreshold(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), unusableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
    then(wallet).should(never()).addTransferWebhook(ETH_ACCOUNT, 0);
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us but cannot deliver every transfer (suspended, or missing the wallet's token "
        + "transfers); another is added coin=eth walletId=fedcba9876543210fedcba9876543210 confirmations=12");
  }

  @Test
  void shouldReportAnUnusableWebhookBesideAUsableOneAndAddNothing(CapturedOutput output) {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT))
      .willReturn(List.of(usableWebhook(0), unusableWebhook(12), usableWebhook(12)));

    // when
    service.reconcile();

    // then
    then(wallet).should(never()).addTransferWebhook(ETH_ACCOUNT, 12);
    assertThat(output.getOut()).contains("WARN").contains(
      "A transfer webhook calls us but cannot deliver every transfer (suspended, or missing the wallet's token "
        + "transfers); a usable one at the same confirmations is in place, so none is added coin=eth "
        + "walletId=fedcba9876543210fedcba9876543210 confirmations=12")
      .doesNotContain("another is added");
  }

  @Test
  void shouldAddNothingOnASecondRunOnceTheWebhooksExist() {
    // given
    givenTheTestWallets();
    given(wallet.transferWebhooks(BTC_ACCOUNT))
      .willReturn(List.of())
      .willReturn(List.of(usableWebhook(0), usableWebhook(2)));
    given(wallet.transferWebhooks(ETH_ACCOUNT))
      .willReturn(List.of())
      .willReturn(List.of(usableWebhook(0), usableWebhook(12)));
    service.reconcile();

    // when
    service.reconcile();

    // then
    then(wallet).should(times(1)).addTransferWebhook(BTC_ACCOUNT, 0);
    then(wallet).should(times(1)).addTransferWebhook(BTC_ACCOUNT, 2);
    then(wallet).should(times(1)).addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should(times(1)).addTransferWebhook(ETH_ACCOUNT, 12);
  }

  @Test
  void shouldReconcileTheNextWalletWhenOneFailsAndReportTheRunFailed() {
    // given
    givenTheTestWallets();
    var failure = WalletServerException.whileAddingWebhook(BTC_ACCOUNT.walletId(), new IOException("reset"));
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willReturn(List.of());
    willThrow(failure).given(wallet).addTransferWebhook(BTC_ACCOUNT, 0);
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of());

    // when / then
    assertThatThrownBy(() -> service.reconcile())
      .isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessageContaining(BTC_ACCOUNT.walletId())
      .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(failure));
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 0);
    then(wallet).should().addTransferWebhook(ETH_ACCOUNT, 12);
  }

  @Test
  void shouldRecordEveryWalletThatFails() {
    // given
    givenTheTestWallets();
    var btcFailure = WalletClientException.whileListingWebhooks(BTC_ACCOUNT.walletId(), new IOException("401"));
    var ethFailure = WalletResponseException.unexpectedResponse("no webhooks for wallet " + ETH_ACCOUNT.walletId());
    given(wallet.transferWebhooks(BTC_ACCOUNT)).willThrow(btcFailure);
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willThrow(ethFailure);

    // when / then
    assertThatThrownBy(() -> service.reconcile())
      .isInstanceOf(TransferWebhookReconciliationException.class)
      .hasMessageContaining(BTC_ACCOUNT.walletId())
      .hasMessageContaining(ETH_ACCOUNT.walletId())
      .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(btcFailure, ethFailure));
  }

  @Test
  void shouldListAgainAfterAFailedAddAndAddOnlyWhatIsStillMissing() {
    // given
    givenTheTestWallets();
    var failure = WalletServerException.whileAddingWebhook(BTC_ACCOUNT.walletId(), new IOException("timeout"));
    given(wallet.transferWebhooks(BTC_ACCOUNT))
      .willReturn(List.of())
      .willReturn(List.of(usableWebhook(0)));
    given(wallet.transferWebhooks(ETH_ACCOUNT)).willReturn(List.of(usableWebhook(0), usableWebhook(12)));
    willDoNothing().given(wallet).addTransferWebhook(BTC_ACCOUNT, 0);
    willThrow(failure).willDoNothing().given(wallet).addTransferWebhook(BTC_ACCOUNT, 2);
    assertThatThrownBy(() -> service.reconcile()).isInstanceOf(TransferWebhookReconciliationException.class);

    // when
    service.reconcile();

    // then
    then(wallet).should(times(2)).transferWebhooks(BTC_ACCOUNT);
    then(wallet).should(times(1)).addTransferWebhook(BTC_ACCOUNT, 0);
    then(wallet).should(times(2)).addTransferWebhook(BTC_ACCOUNT, 2);
  }
}
