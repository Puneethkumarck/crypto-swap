package com.cryptoswap.exchange.common;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositDroppedNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningDecision;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPosting;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.ledger.api.model.PostingFixtures.posted;
import static com.cryptoswap.ledger.api.model.PostingFixtures.refused;
import static com.cryptoswap.venue.api.model.DepositWatchContractFixtures.creditedFor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.client.ExchangeServiceClient;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import io.grpc.StatusRuntimeException;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;

// The steps the Exchange's business tests share: creating an Exchange and waiting for its Workflow, playing the other
// services' events on their topics as they publish them (each keyed by the Exchange ID), and reading what
// exchange-service answers and publishes. The topic names come from the service's routing.
public class ExchangeBusinessTestHelper {

  public static final Duration PATIENCE = Duration.ofSeconds(30);

  private final ExchangeServiceClient exchangeServiceClient;
  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final KafkaTestProducer otherServices;

  // The caller closes the producer.
  public ExchangeBusinessTestHelper(ExchangeServiceClient exchangeServiceClient, ObjectMapper objectMapper,
    WorkflowClient workflowClient, TestContext context, KafkaTestProducer otherServices) {
    this.exchangeServiceClient = exchangeServiceClient;
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = context;
    this.otherServices = otherServices;
  }

  // Creates an Exchange, its checks stubbed to pass by the caller, and waits for its Workflow to run.
  public ExchangeResponse createdWithRunningWorkflow() {
    return createdWithRunningWorkflow(CREATE_EXCHANGE_REQUEST);
  }

  // As createdWithRunningWorkflow, from this request.
  public ExchangeResponse createdWithRunningWorkflow(CreateExchangeRequest request) {
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(), request);
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    return created;
  }

  // custody-service's notification of the Exchange's 0.5 BTC deposit with these confirmations.
  public void publishDeposit(ExchangeResponse created, int confirmations) {
    publishDeposit(depositNotification(created.exchangeId(), confirmations));
  }

  public void publishDeposit(DepositNotification notification) {
    otherServices.send(CustodyTopics.DEPOSIT_NOTIFICATIONS, String.valueOf(notification.exchangeId()),
      objectMapper.writeValueAsString(notification));
  }

  // custody-service's drop of the Exchange's 0.5 BTC deposit (#76).
  public void publishDropped(ExchangeResponse created) {
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(depositDroppedNotification(created.exchangeId())));
  }

  // ledger-service's result for the Exchange's 0.5 BTC deposit Posting: recorded.
  public void publishPosted(ExchangeResponse created) {
    publishPostingResult(posted(depositReceivedPosting(created.exchangeId(), "0.5", Asset.BTC)));
  }

  // ledger-service's result for the Exchange's 0.5 BTC deposit Posting: refused.
  public void publishRefused(ExchangeResponse created) {
    publishPostingResult(refused(depositReceivedPosting(created.exchangeId(), "0.5", Asset.BTC),
      RefusalReason.UNBALANCED));
  }

  // compliance-service's decision on the Exchange's deposit screening request.
  public void publishDecision(ExchangeResponse created, Decision decision) {
    otherServices.send(context.screeningResults(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(depositScreeningDecision(created.exchangeId(), decision)));
  }

  // custody-service's result for the Exchange's sweep of its 0.5 BTC deposit to the Venue: confirmed on chain with
  // the hash and a fee of 0.0001 BTC.
  public void publishSweepCompleted(ExchangeResponse created) {
    publishTransferResult(completed(sweepOf(created), SOME_SWEEP_HASH, new BigDecimal("0.0001"), AssetCode.BTC));
  }

  // custody-service's result for the Exchange's sweep: refused, nothing sent.
  public void publishSweepFailed(ExchangeResponse created) {
    publishTransferResult(failed(sweepOf(created), "400 InsufficientBalance"));
  }

  // venue-service's report that the Venue credited the Exchange's sweep.
  public void publishCredited(ExchangeResponse created) {
    otherServices.send(context.venueCredits(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(creditedFor(watchRequest(created.exchangeId(),
        com.cryptoswap.venue.api.model.Asset.BTC, SOME_SWEEP_HASH), "0.5")));
  }

  // ledger-service's result for the Exchange's sweep Posting: recorded.
  public void publishSweepPosted(ExchangeResponse created) {
    publishPostingResult(posted(sweepPosting(created.exchangeId(), Asset.BTC, "0.5", Asset.BTC, "0.0001")));
  }

  // venue-service's result for one of the Exchange's Venue Orders.
  public void publishOrderResult(VenueOrderSettledEvent result) {
    otherServices.send(context.orderResults(), result.exchangeId().toString(), objectMapper.writeValueAsString(result));
  }

  // venue-service's result for the Exchange's payout withdrawal.
  public void publishWithdrawalResult(WithdrawalSettledEvent result) {
    otherServices.send(context.withdrawResults(), result.exchangeId().toString(),
      objectMapper.writeValueAsString(result));
  }

  // ledger-service's result for a Posting the Exchange requested: recorded.
  public void publishPosted(PostingRequestedEvent request) {
    publishPostingResult(posted(request));
  }

  public void awaitAnswer(ExchangeResponse expected) {
    awaitAnswer(expected, PATIENCE);
  }

  public void awaitAnswer(ExchangeResponse expected, Duration patience) {
    await().atMost(patience).untilAsserted(
      () -> assertThat(exchangeServiceClient.exchange(expected.exchangeId())).isEqualTo(expected));
  }

  public List<ExchangeStatusChangedEvent> statusChanges(List<ConsumerRecord<String, String>> records) {
    return records.stream()
      .map(record -> objectMapper.readValue(record.value(), ExchangeStatusChangedEvent.class))
      .toList();
  }

  public WorkflowExecutionStatus workflowStatus(UUID exchangeId) {
    return workflowStatus(workflowClient, exchangeId);
  }

  // The status of the Exchange's Workflow on Temporal; for a test that plays no other service.
  public static WorkflowExecutionStatus workflowStatus(WorkflowClient workflowClient, UUID exchangeId) {
    return workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus();
  }

  public static Predicate<ConsumerRecord<String, String>> keyedBy(ExchangeResponse created) {
    var key = created.exchangeId().toString();
    return record -> key.equals(record.key());
  }

  // The sweep request custody-service receives for the Exchange's 0.5 BTC deposit.
  public static RequestTransferCommand sweepOf(ExchangeResponse created) {
    return sweepRequest(created.exchangeId(), AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS);
  }

  private void publishTransferResult(TransferSettledEvent result) {
    otherServices.send(context.transferResults(), String.valueOf(result.exchangeId()),
      objectMapper.writeValueAsString(result));
  }

  private void publishPostingResult(PostingProcessedEvent result) {
    otherServices.send(context.postingResults(), String.valueOf(result.exchangeId()),
      objectMapper.writeValueAsString(result));
  }
}
