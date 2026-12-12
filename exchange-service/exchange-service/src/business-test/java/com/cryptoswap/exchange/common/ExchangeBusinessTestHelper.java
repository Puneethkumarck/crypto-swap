package com.cryptoswap.exchange.common;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositDroppedNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningReference;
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

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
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

public class ExchangeBusinessTestHelper {

  public static final Duration PATIENCE = Duration.ofSeconds(30);

  private final ExchangeServiceClient exchangeServiceClient;
  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final KafkaTestProducer otherServices;

  public ExchangeBusinessTestHelper(ExchangeServiceClient exchangeServiceClient, ObjectMapper objectMapper,
    WorkflowClient workflowClient, TestContext context, KafkaTestProducer otherServices) {
    this.exchangeServiceClient = exchangeServiceClient;
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = context;
    this.otherServices = otherServices;
  }

  public ExchangeResponse createdWithRunningWorkflow() {
    return createdWithRunningWorkflow(CREATE_EXCHANGE_REQUEST);
  }

  public ExchangeResponse createdWithRunningWorkflow(CreateExchangeRequest request) {
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(), request);
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    return created;
  }

  public void publishDeposit(ExchangeResponse created, int confirmations) {
    publishDeposit(depositNotification(created.exchangeId(), confirmations));
  }

  public void publishDeposit(DepositNotification notification) {
    otherServices.send(CustodyTopics.DEPOSIT_NOTIFICATIONS, String.valueOf(notification.exchangeId()),
      objectMapper.writeValueAsString(notification));
  }

  public void publishDropped(ExchangeResponse created) {
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(depositDroppedNotification(created.exchangeId())));
  }

  public void publishPosted(ExchangeResponse created) {
    publishPostingResult(posted(depositReceivedPosting(created.exchangeId(), "0.5", Asset.BTC)));
  }

  public void publishRefused(ExchangeResponse created) {
    publishPostingResult(refused(depositReceivedPosting(created.exchangeId(), "0.5", Asset.BTC),
      RefusalReason.UNBALANCED));
  }

  public void publishDecision(ExchangeResponse created, Decision decision) {
    otherServices.send(context.screeningResults(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(depositScreeningDecision(created.exchangeId(), decision)));
  }

  public void publishDecision(ExchangeResponse created, String reference, Decision decision) {
    otherServices.send(context.screeningResults(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositScreeningDecision(created.exchangeId(), reference, decision)));
  }

  public void publishRefundAddressCleared(ExchangeResponse created) {
    publishRefundAddressDecision(created, 1, Decision.PROCEED);
  }

  public void publishRefundAddressDecision(ExchangeResponse created, int number, Decision decision) {
    publishAddressDecision(created, refundScreeningReference(created.exchangeId(), number), decision);
  }

  public void publishAddressDecision(ExchangeResponse created, String reference, Decision decision) {
    otherServices.send(context.addressScreeningResults(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(new AddressScreeningDecision(created.exchangeId(), reference, decision)));
  }

  public void publishSweepCompleted(ExchangeResponse created) {
    publishSweepCompleted(created, SOME_SWEEP_HASH);
  }

  public void publishSweepCompleted(ExchangeResponse created, String hash) {
    publishTransferResult(completed(sweepOf(created), hash, new BigDecimal("0.0001"), AssetCode.BTC));
  }

  public void publishSweepFailed(ExchangeResponse created) {
    publishTransferResult(failed(sweepOf(created), "400 InsufficientBalance"));
  }

  public void publishCredited(ExchangeResponse created) {
    otherServices.send(context.venueCredits(), created.exchangeId().toString(),
      objectMapper.writeValueAsString(creditedFor(watchRequest(created.exchangeId(),
        com.cryptoswap.venue.api.model.Asset.BTC, SOME_SWEEP_HASH), "0.5")));
  }

  public void publishSweepPosted(ExchangeResponse created) {
    publishPostingResult(posted(sweepPosting(created.exchangeId(), Asset.BTC, "0.5", Asset.BTC, "0.0001")));
  }

  public void publishOrderResult(VenueOrderSettledEvent result) {
    otherServices.send(context.orderResults(), result.exchangeId().toString(), objectMapper.writeValueAsString(result));
  }

  public void publishWithdrawalResult(WithdrawalSettledEvent result) {
    otherServices.send(context.withdrawResults(), result.exchangeId().toString(),
      objectMapper.writeValueAsString(result));
  }

  public void publishPosted(PostingRequestedEvent request) {
    publishPostingResult(posted(request));
  }

  public void publishRefused(PostingRequestedEvent request) {
    publishPostingResult(refused(request, RefusalReason.UNBALANCED));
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

  public static WorkflowExecutionStatus workflowStatus(WorkflowClient workflowClient, UUID exchangeId) {
    return workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus();
  }

  public static Predicate<ConsumerRecord<String, String>> keyedBy(ExchangeResponse created) {
    var key = created.exchangeId().toString();
    return record -> key.equals(record.key());
  }

  public static RequestTransferCommand sweepOf(ExchangeResponse created) {
    return sweepRequest(created.exchangeId(), AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS);
  }

  public void publishTransferResult(TransferSettledEvent result) {
    otherServices.send(context.transferResults(), String.valueOf(result.exchangeId()),
      objectMapper.writeValueAsString(result));
  }

  private void publishPostingResult(PostingProcessedEvent result) {
    otherServices.send(context.postingResults(), String.valueOf(result.exchangeId()),
      objectMapper.writeValueAsString(result));
  }
}
