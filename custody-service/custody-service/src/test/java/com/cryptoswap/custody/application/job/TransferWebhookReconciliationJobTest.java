package com.cryptoswap.custody.application.job;

import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.BTC_ACCOUNT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.webhook.TransferWebhookService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class TransferWebhookReconciliationJobTest {

  private static final TransferWebhookReconciliationException WALLET_FAILED = TransferWebhookReconciliationException
    .walletsFailed(List.of(WalletServerException.whileListingWebhooks(BTC_ACCOUNT.walletId(),
      new IOException("connection refused"))));

  @Mock
  private TransferWebhookService service;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

  private TransferWebhookReconciliationJob job;

  @BeforeEach
  void setUp() {
    job = new TransferWebhookReconciliationJob(service, meterRegistry);
  }

  private double failedGauge() {
    return meterRegistry.get(TransferWebhookReconciliationJob.FAILED).gauge().value();
  }

  @Test
  void shouldReadZeroBeforeTheFirstRun() {
    // when / then
    assertThat(failedGauge()).isZero();
  }

  @Test
  void shouldReconcileThroughTheDomain() {
    // when
    job.reconcile();

    // then
    then(service).should().reconcile();
    assertThat(failedGauge()).isZero();
  }

  @Test
  void shouldRaiseTheAlertAtOnceWhenARunFails(CapturedOutput output) {
    // given
    willThrow(WALLET_FAILED).given(service).reconcile();

    // when
    job.reconcile();

    // then
    assertThat(failedGauge()).isEqualTo(1.0);
    assertThat(output.getOut()).containsPattern(
      "ERROR .*Reconciling the transfer webhooks failed; deposits may go unreported until a run succeeds");
  }

  @Test
  void shouldRaiseTheAlertWhenAWalletIsNotConfigured() {
    // given
    willThrow(new IllegalStateException("No BitGo wallet is configured for BTC")).given(service).reconcile();

    // when
    job.reconcile();

    // then
    assertThat(failedGauge()).isEqualTo(1.0);
  }

  @Test
  void shouldClearTheAlertWhenALaterRunSucceeds() {
    // given
    willThrow(WALLET_FAILED).willDoNothing().given(service).reconcile();
    job.reconcile();

    // when
    job.reconcile();

    // then
    assertThat(failedGauge()).isZero();
  }

  @Test
  void shouldRaiseTheAlertAgainWhenARunFailsAfterASuccess() {
    // given
    willDoNothing().willThrow(WALLET_FAILED).given(service).reconcile();
    job.reconcile();

    // when
    job.reconcile();

    // then
    assertThat(failedGauge()).isEqualTo(1.0);
  }
}
