package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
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

// A Guest's 0.5 BTC deposit, played as custody-service publishes it on its deposit notification topic, moves the
// Exchange to Confirming. The test reads only what a consumer of exchange-service can: its public API, through
// exchange-service-client, and its Status topic. A BTC deposit needs the 2 confirmations the service ships with.
class ExchangeDepositBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach the Status topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context, custody);
  }

  @AfterEach
  void closeTopics() {
    statusTopic.close();
    custody.close();
  }

  @Test
  void shouldAnswerConfirmingWithTheDepositAndPublishTheStatusChange() {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();

    // when
    helper.publishDeposit(created, 0);

    // then
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 0));
    assertThat(helper.statusChanges(statusTopic.await(keyedBy(created), 1, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  // Confirmed, the deposit is recorded and screened (ExchangeDepositScreeningBusinessTest) still in Confirming.
  @Test
  void shouldAnswerTheConfirmationsReachedOnceTheDepositHasThem() {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 1);
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 1));

    // when
    helper.publishDeposit(created, 2);

    // then
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 2));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  // custody-service publishes at least once, so a notification can arrive twice. The next notification of the same
  // Exchange is on the same partition, so once it is applied the redelivered one has been consumed before it.
  @Test
  void shouldApplyARedeliveredNotificationOnce() {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    var notification = depositNotification(created.exchangeId(), 0);
    helper.publishDeposit(notification);
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 0));
    helper.publishDeposit(notification);

    // when
    helper.publishDeposit(created, 1);

    // then
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 1));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  // When the change happened is the service's own clock; the comparisons leave it out.
  private static ExchangeStatusChangedEvent confirming(ExchangeResponse created) {
    return confirmingStatusChanged(created.exchangeId(), Instant.EPOCH);
  }
}
