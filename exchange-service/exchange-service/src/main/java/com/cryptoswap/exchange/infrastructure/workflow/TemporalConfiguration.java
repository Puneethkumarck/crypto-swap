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

// exchange-service's Temporal client and worker (ADR-0024). Temporal's Spring Boot starter is built on
// Spring Boot 2.7, so the SDK is wired here, with the Activities as Spring beans. The service stubs connect on
// first use; the worker starts polling once the context has started and stops before it closes.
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
    HoldingActivities holdingActivities, HoldingPostingActivities holdingPostingActivities) {
    var factory = WorkerFactory.newInstance(client);
    var worker = factory.newWorker(properties.taskQueue());
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(depositActivities, postingActivities, screeningActivities,
      sweepActivities, venueCreditActivities, sweepPostingActivities, venueOrderActivities,
      venueOrderPostingActivities, payoutActivities, payoutPostingActivities, refundActivities,
      refundPostingActivities, approvalActivities, cooldownActivities, holdingActivities, holdingPostingActivities);
    return factory;
  }

  @Bean
  SmartLifecycle temporalWorker(WorkerFactory factory) {
    return new TemporalWorkerLifecycle(factory);
  }

  // Starts the worker with the context, and shuts it down, waiting for tasks in flight, when the context closes. A
  // context can be stopped and started again before it closes (a test framework pauses one it is not using), and a
  // WorkerFactory cannot start again once shut down, so a stop only pauses polling.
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
