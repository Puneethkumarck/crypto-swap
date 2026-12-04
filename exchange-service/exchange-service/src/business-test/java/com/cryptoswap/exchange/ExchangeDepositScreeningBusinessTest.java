package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.exchangingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.verifyingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.delayedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.verifyingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

// A confirmed deposit is recorded in the Ledger and then screened before anything moves (#21): exchange-service asks
// ledger-service and then compliance-service on their request topics, and the test plays their results on their
// result topics, as custody-service's deposit notifications are played on theirs.
class ExchangeDepositScreeningBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach the Status topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeDepositScreeningBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient, Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldAskTheLedgerToRecordTheDepositOnceItIsConfirmedAndNotScreenItYet() {
    // given
    var created = createdWithRunningWorkflow();

    // when
    helper.publishDeposit(created, 2);

    // then
    assertThat(postingTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(depositReceivedPosting(created.exchangeId(), "0.5", com.cryptoswap.ledger.api.model.Asset.BTC));
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).isEmpty();
  }

  @Test
  void shouldAskForScreeningOnceTheLedgerRecordedTheDeposit() {
    // given
    var created = postingRequested();

    // when
    helper.publishPosted(created);

    // then
    assertThat(screeningTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), DepositScreeningRequest.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(depositScreeningRequest(created.exchangeId(), created.depositAddress(), SOME_TRANSACTION_HASH,
        "0.5", com.cryptoswap.compliance.api.model.Asset.BTC));
  }

  // A refused Posting stops the Exchange for an operator, and the Guest is told it is taking longer (ADR-0024).
  @Test
  void shouldAnswerDelayedAndNotScreenTheDepositWhenTheLedgerRefusesIt() {
    // given
    var created = postingRequested();

    // when
    helper.publishRefused(created);

    // then
    helper.awaitAnswer(delayedExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH));
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).isEmpty();
  }

  // custody-service and ledger-service publish at least once, so the notification that confirmed the deposit and the
  // Posting result can arrive again.
  @Test
  void shouldAskTheLedgerAndForScreeningOnceWhenTheConfirmationAndThePostingResultAreRedelivered() {
    // given
    var created = screeningRequested();

    // when
    helper.publishDeposit(created, 2);
    helper.publishPosted(created);

    // then
    assertThat(postingTopic.readFor(keyedBy(created), QUIET)).hasSize(1);
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).hasSize(1);
  }

  @Test
  void shouldAskNothingBeforeTheDepositIsConfirmed() {
    // given
    var created = createdWithRunningWorkflow();

    // when
    helper.publishDeposit(created, 1);

    // then
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 1));
    assertThat(postingTopic.readFor(keyedBy(created), QUIET)).isEmpty();
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).isEmpty();
  }

  // A clear deposit is swept to the Venue (#24), which moves the Exchange to Exchanging; it is never held.
  @Test
  void shouldSweepTheDepositWhenScreeningLetsItProceed() {
    // given
    var created = screeningRequested();
    givenTheVenueGivesItsFundingAddress();

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(ExchangeBusinessTestHelper.sweepOf(created));
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, false));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldAnswerVerifyingWithItsReasonWhenScreeningHoldsTheDeposit() {
    // given
    var created = screeningRequested();

    // when
    helper.publishDecision(created, Decision.HOLD);

    // then
    helper.awaitAnswer(verifyingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH));
    assertThat(helper.statusChanges(statusTopic.await(keyedBy(created), 2, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        verifyingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // compliance-service publishes at least once, so a decision can arrive twice.
  @Test
  void shouldApplyARedeliveredDecisionOnce() {
    // given
    var created = screeningRequested();
    helper.publishDecision(created, Decision.HOLD);

    // when
    helper.publishDecision(created, Decision.HOLD);

    // then
    helper.awaitAnswer(verifyingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        verifyingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private ExchangeResponse createdWithRunningWorkflow() {
    givenEveryCheckPasses();
    return helper.createdWithRunningWorkflow();
  }

  // An Exchange whose deposit is confirmed and whose Posting request ledger-service has received.
  private ExchangeResponse postingRequested() {
    var created = createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  // An Exchange whose deposit ledger-service recorded and whose screening request compliance-service has received.
  private ExchangeResponse screeningRequested() {
    var created = postingRequested();
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }
}
