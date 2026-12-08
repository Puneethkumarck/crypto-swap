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

// An Exchange finished with its Deposit Address keeps it through the cooldown, then asks custody-service to release it
// on its release topic, keyed by the Exchange ID, unless a transfer other than the deposit arrived meanwhile (#33).
// The deposit and late-deposit windows and the cooldown are a few seconds here, so the Workflow's timers fire on the
// Temporal dev server while the test waits; an Exchange that sees no deposit is Expired, then finished with its
// address when its late-deposit window ends. The test reads only what a consumer of exchange-service can: its public
// API, its Status topic and custody-service's release topic. ExchangePayoutBusinessTest proves the release of a Finished Exchange.
@TestPropertySource(properties = {
  "application.exchange.deposit-window=PT5S",
  "application.exchange.late-deposit-window=PT3S",
  "application.exchange.deposit-address-cooldown=PT15S"})
class DepositAddressCooldownBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);
  private static final Duration TWICE_THE_COOLDOWN = Duration.ofSeconds(30);
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer custody;
  private KafkaTestTopic releaseTopic;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  DepositAddressCooldownBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient, Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(context.kafkaBrokers());
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context, custody);
  }

  @AfterEach
  void closeTopics() {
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
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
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
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // An Exchange whose deposit window of a few seconds starts now; it does not wait for the Workflow, whose expiry
  // timer may fire as soon as it starts.
  private ExchangeResponse created() {
    givenEveryCheckPasses();
    return create();
  }

  private ExchangeResponse create() {
    return exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
  }
}
