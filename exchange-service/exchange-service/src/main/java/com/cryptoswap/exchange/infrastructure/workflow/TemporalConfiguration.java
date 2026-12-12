package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.application.config.TemporalProperties;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TemporalConfiguration {

  @Bean(destroyMethod = "shutdown")
  WorkflowServiceStubs workflowServiceStubs(TemporalProperties properties) {
    return WorkflowServiceStubs.newServiceStubs(WorkflowServiceStubsOptions.newBuilder()
      .setTarget(properties.target())
      .build());
  }

  @Bean
  WorkflowClient workflowClient(WorkflowServiceStubs stubs, TemporalProperties properties) {
    return WorkflowClient.newInstance(stubs, WorkflowClientOptions.newBuilder()
      .setNamespace(properties.namespace())
      .build());
  }

  @Bean
  WorkerFactory workerFactory(WorkflowClient client, TemporalProperties properties,
    DepositActivities depositActivities, PostingActivities postingActivities,
    ScreeningActivities screeningActivities, SweepActivities sweepActivities,
    VenueCreditActivities venueCreditActivities, SweepPostingActivities sweepPostingActivities,
    VenueOrderActivities venueOrderActivities, VenueOrderPostingActivities venueOrderPostingActivities,
    PayoutActivities payoutActivities, PayoutPostingActivities payoutPostingActivities,
    RefundActivities refundActivities, RefundPostingActivities refundPostingActivities,
    ApprovalActivities approvalActivities, CooldownActivities cooldownActivities,
    HoldingActivities holdingActivities, HoldingPostingActivities holdingPostingActivities,
    RecoveryActivities recoveryActivities, ReturnActivities returnActivities,
    ExtraDepositActivities extraDepositActivities, RefundScreeningActivities refundScreeningActivities) {
    var factory = WorkerFactory.newInstance(client);
    var worker = factory.newWorker(properties.taskQueue());
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class, ExtraDepositWorkflowImpl.class);
    worker.registerActivitiesImplementations(depositActivities, postingActivities, screeningActivities,
      sweepActivities, venueCreditActivities, sweepPostingActivities, venueOrderActivities,
      venueOrderPostingActivities, payoutActivities, payoutPostingActivities, refundActivities,
      refundPostingActivities, approvalActivities, cooldownActivities, holdingActivities, holdingPostingActivities,
      recoveryActivities, returnActivities, extraDepositActivities, refundScreeningActivities);
    return factory;
  }

  @Bean
  SmartLifecycle temporalWorker(WorkerFactory factory) {
    return new TemporalWorkerLifecycle(factory);
  }

  static final class TemporalWorkerLifecycle implements SmartLifecycle, DisposableBean {

    private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(10);

    private final WorkerFactory factory;
    private volatile boolean running;

    TemporalWorkerLifecycle(WorkerFactory factory) {
      this.factory = factory;
    }

    @Override
    public void start() {
      if (factory.isStarted()) {
        factory.resumePolling();
      } else {
        factory.start();
      }
      running = true;
    }

    @Override
    public void stop() {
      factory.suspendPolling();
      running = false;
    }

    @Override
    public void destroy() {
      factory.shutdown();
      factory.awaitTermination(SHUTDOWN_WAIT.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public boolean isRunning() {
      return running;
    }
  }
}
