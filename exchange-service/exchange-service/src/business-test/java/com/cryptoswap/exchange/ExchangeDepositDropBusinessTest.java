package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.waitingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static org.assertj.core.api.Assertions.assertThat;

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

// custody-service's drop of a Guest's 0.5 BTC deposit, played as custody-service publishes it on its deposit-dropped
// topic (#76): while the deposit gains confirmations the Exchange returns to Waiting; once it has them nothing
// changes. The test reads only what a consumer of exchange-service can: its public API and its Status topic.
class ExchangeDepositDropBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach the Status topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeDepositDropBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
  void shouldAnswerWaitingWithNoDepositAndPublishTheStatusChangeWhenTheDepositIsDropped() {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 1);
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 1));

    // when
    helper.publishDropped(created);

    // then
    helper.awaitAnswer(exchangeResponse(created.exchangeId(), created.depositDeadline()));
    assertThat(helper.statusChanges(statusTopic.await(keyedBy(created), 2, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        waitingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // A drop after the confirmations is an operator's: the deposit may be in the Ledger already.
  @Test
  void shouldChangeNothingWhenADepositWithItsConfirmationsIsDropped() {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 2));

    // when
    helper.publishDropped(created);

    // then
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH));
    helper.awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, 2));
  }
}
