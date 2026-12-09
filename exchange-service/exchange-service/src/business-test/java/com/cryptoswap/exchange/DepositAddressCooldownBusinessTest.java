package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.expiredStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.expiredExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.SettledExchange;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
  "application.exchange.deposit-window=PT5S",
  "application.exchange.late-deposit-window=PT3S",
  "application.exchange.deposit-address-cooldown=PT15S"})
class DepositAddressCooldownBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);
  private static final Duration TWICE_THE_COOLDOWN = Duration.ofSeconds(30);
  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final JdbcTemplate jdbcTemplate;

  private KafkaTestProducer custody;
  private KafkaTestTopic releaseTopic;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;
  private SettledExchange settledExchange;

  @Autowired
  DepositAddressCooldownBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient, Environment environment, EventRouting routing, JdbcTemplate jdbcTemplate) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(context.kafkaBrokers());
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context, custody);
    settledExchange = new SettledExchange(context.kafkaBrokers(), workflowClient, jdbcTemplate);
  }

  @AfterEach
  void closeTopics() {
    settledExchange.close();
    releaseTopic.close();
    statusTopic.close();
    custody.close();
  }

  @Test
  void shouldReleaseTheAddressOfAnExpiredExchangeOnceTheCooldownEnds() {
    // given
    givenEveryCheckPasses();

    // when
    var created = create();

    // then
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(release -> objectMapper.readValue(release.value(), ReleaseDepositAddressCommand.class))
      .containsExactly(releaseDepositAddressCommand(created.exchangeId()));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldKeepTheAddressForAnotherTransferSentDuringTheCooldown() {
    // given
    var created = created();
    helper.awaitAnswer(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()), PATIENCE);
    var inTheCooldown = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plusSeconds(2);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(inTheCooldown));

    // when
    helper.publishDeposit(depositNotification(created.exchangeId(), OTHER_TRANSFER_ID, "0xother", 0));

    // then
    assertThat(releaseTopic.readFor(keyedBy(created), TWICE_THE_COOLDOWN)).isEmpty();
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private ExchangeResponse created() {
    givenEveryCheckPasses();
    return create();
  }

  private ExchangeResponse create() {
    return exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
  }
}
