package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.expiredStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.expiredExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.ExchangeResponse;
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
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

// A Guest who sends no deposit sees the Exchange Expired once its deadline passes, and a deposit that arrives
// within the late-deposit window returns it to Confirming (#29). The deposit window is a few seconds here, so the
// Exchange Workflow's expiry timer fires on the Temporal dev server while the test waits. The test reads only what
// a consumer of exchange-service can: its public API and its Status topic.
@TestPropertySource(properties = "application.exchange.deposit-window=PT5S")
class ExchangeExpiryBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeExpiryBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
  void shouldAnswerExpiredAndPublishTheStatusChangeWhenNoDepositArrives() {
    // given
    var created = created();

    // when
    helper.awaitAnswer(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()), PATIENCE);

    // then
    assertThat(helper.statusChanges(statusTopic.await(keyedBy(created), 1, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldReturnAnExpiredExchangeToConfirmingOnALateDeposit() {
    // given
    var created = created();
    helper.awaitAnswer(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()), PATIENCE);

    // when
    helper.publishDeposit(depositNotification(created.exchangeId(), 0));

    // then
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 0), PATIENCE);
    assertThat(helper.statusChanges(statusTopic.await(keyedBy(created), 2, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH),
        confirmingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // An Exchange whose deposit window of a few seconds starts now; it does not wait for the Workflow, whose expiry
  // timer may fire as soon as it starts.
  private ExchangeResponse created() {
    givenEveryCheckPasses();
    return exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
  }
}
