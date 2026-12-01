package com.cryptoswap.custody.application.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.application.config.TransferWebhookRegistrationProperties;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.webhook.TransferWebhookService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

@ExtendWith(MockitoExtension.class)
class TransferWebhookRegistrationTest {

  private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final TransferWebhookRegistrationProperties PROPERTIES = new TransferWebhookRegistrationProperties(
    true, 4, Duration.ofSeconds(10), 2.0, Duration.ofSeconds(25));
  private static final RuntimeException UNAVAILABLE = WalletServerException.whileListingWebhooks("w1",
    new IOException("connection refused"));

  @Mock
  private TransferWebhookService service;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private final RecordingScheduler scheduler = new RecordingScheduler();

  private TransferWebhookRegistration registration(TransferWebhookRegistrationProperties properties) {
    return new TransferWebhookRegistration(service, properties, CLOCK, meterRegistry, scheduler);
  }

  private double failedGauge() {
    return meterRegistry.get(TransferWebhookRegistration.FAILED).gauge().value();
  }

  @Test
  void shouldScheduleTheFirstAttemptAtOnceAfterStartUp() {
    // given
    var registration = registration(PROPERTIES);

    // when
    registration.start();

    // then
    assertThat(scheduler.times).containsExactly(NOW);
    then(service).shouldHaveNoInteractions();
  }

  @Test
  void shouldScheduleNothingWhenSwitchedOff() {
    // given
    var registration = registration(
      new TransferWebhookRegistrationProperties(false, 4, Duration.ofSeconds(10), 2.0, Duration.ofSeconds(25)));

    // when
    registration.start();

    // then
    assertThat(scheduler.times).isEmpty();
  }

  @Test
  void shouldReconcileOnceWhenTheFirstAttemptSucceeds() {
    // given
    var registration = registration(PROPERTIES);
    registration.start();

    // when
    scheduler.runAll();

    // then
    then(service).should(times(1)).reconcile();
    assertThat(scheduler.times).containsExactly(NOW);
    assertThat(failedGauge()).isZero();
  }

  @Test
  void shouldTryAgainWithAGrowingBackoffCappedAtTheMaximum() {
    // given
    var registration = registration(PROPERTIES);
    willThrow(UNAVAILABLE).willThrow(UNAVAILABLE).willThrow(UNAVAILABLE).willDoNothing().given(service).reconcile();
    registration.start();

    // when
    scheduler.runAll();

    // then
    then(service).should(times(4)).reconcile();
    assertThat(scheduler.times).containsExactly(NOW, NOW.plusSeconds(10), NOW.plusSeconds(20), NOW.plusSeconds(25));
    assertThat(failedGauge()).isZero();
  }

  @Test
  void shouldGiveUpAfterTheLastAttemptAndRaiseTheGauge() {
    // given
    var registration = registration(PROPERTIES);
    willThrow(UNAVAILABLE).given(service).reconcile();
    registration.start();

    // when
    scheduler.runAll();

    // then
    then(service).should(times(4)).reconcile();
    assertThat(scheduler.times).hasSize(4);
    assertThat(failedGauge()).isEqualTo(1.0);
  }

  @Test
  void shouldStartWithTheGaugeDown() {
    // when
    registration(PROPERTIES);

    // then
    assertThat(failedGauge()).isZero();
  }

  // Runs what is scheduled when asked, in order, and records when each run was due.
  private static final class RecordingScheduler extends SimpleAsyncTaskScheduler {

    private final List<Instant> times = new ArrayList<>();
    private final List<Runnable> pending = new ArrayList<>();

    @Override
    public ScheduledFuture<?> schedule(Runnable task, Instant startTime) {
      times.add(startTime);
      pending.add(task);
      return null;
    }

    void runAll() {
      while (!pending.isEmpty()) {
        pending.removeFirst().run();
      }
    }
  }
}
