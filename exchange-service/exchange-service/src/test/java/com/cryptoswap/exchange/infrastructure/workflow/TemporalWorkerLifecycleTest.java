package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.exchange.infrastructure.workflow.TemporalConfiguration.TemporalWorkerLifecycle;
import io.temporal.worker.WorkerFactory;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// A Spring context is stopped and started again when a test pauses it, and a Temporal WorkerFactory cannot start
// once shut down, so the worker only pauses its polling until the context closes.
@ExtendWith(MockitoExtension.class)
class TemporalWorkerLifecycleTest {

  @Mock
  private WorkerFactory factory;

  @InjectMocks
  private TemporalWorkerLifecycle lifecycle;

  @Test
  void shouldStartTheWorkerWithTheContext() {
    // given
    given(factory.isStarted()).willReturn(false);

    // when
    lifecycle.start();

    // then
    then(factory).should().start();
    assertThat(lifecycle.isRunning()).isTrue();
  }

  @Test
  void shouldPausePollingWhenTheContextStops() {
    // when
    lifecycle.stop();

    // then
    then(factory).should().suspendPolling();
    then(factory).should(never()).shutdown();
    assertThat(lifecycle.isRunning()).isFalse();
  }

  @Test
  void shouldResumePollingWhenAStoppedContextStartsAgain() {
    // given
    given(factory.isStarted()).willReturn(true);

    // when
    lifecycle.start();

    // then
    then(factory).should().resumePolling();
    then(factory).should(never()).start();
    assertThat(lifecycle.isRunning()).isTrue();
  }

  @Test
  void shouldShutTheWorkerDownAndWaitForTasksInFlightWhenTheContextCloses() {
    // when
    lifecycle.destroy();

    // then
    then(factory).should().shutdown();
    then(factory).should().awaitTermination(10_000, TimeUnit.MILLISECONDS);
  }
}
