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
import com.cryptoswap.exchange.common.SettledExchange;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeDepositBusinessTest extends BusinessTest {

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final JdbcTemplate jdbcTemplate;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;
  private SettledExchange settledExchange;

  @Autowired
  ExchangeDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing, JdbcTemplate jdbcTemplate) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context, custody);
    settledExchange = new SettledExchange(context.kafkaBrokers(), workflowClient, jdbcTemplate);
  }

  @AfterEach
  void closeTopics() {
    settledExchange.close();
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
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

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
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  private static ExchangeStatusChangedEvent confirming(ExchangeResponse created) {
    return confirmingStatusChanged(created.exchangeId(), Instant.EPOCH);
  }
}
