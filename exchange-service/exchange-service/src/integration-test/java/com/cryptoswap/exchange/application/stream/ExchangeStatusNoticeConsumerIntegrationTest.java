package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.uniqueAwaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.uniqueFinishedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.notice.NoticeRepository;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkAnswer;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

// Drives the exchangeStatusNotice binding through a real broker, playing exchange-service's own outbox on the Status
// topic, with Postmark a stub (#41). Each test uses an Exchange of its own, awaiting the Guest's answer now.
class ExchangeStatusNoticeConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  // Longer than a record's attempts in the test profile (0.5, 1, 2 and 4 s apart).
  private static final Duration QUIET = Duration.ofSeconds(9);
  private static final Pattern SECRET = Pattern.compile("#secret=([A-Za-z0-9_-]{43})");

  private final String kafkaBrokers;
  private final String topic;
  private final ExchangeRepository exchanges;
  private final NoticeRepository notices;
  private final ActionTokenRepository tokens;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  ExchangeStatusNoticeConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment,
    EventRouting routing, ExchangeRepository exchanges, NoticeRepository notices, ActionTokenRepository tokens,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("status-notification");
    this.exchanges = exchanges;
    this.notices = notices;
    this.tokens = tokens;
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeTopics() {
    deadLetters.close();
    producer.close();
  }

  @Test
  void shouldEmailTheGuestALinkWithATokenOfTheExchangeAndRecordTheNotice() {
    // given
    var exchange = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));

    // when
    send(exchange.publicId(), ExchangeStatus.AWAITING_APPROVAL);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED))
      .get().extracting(notice -> notice.outcome()).isEqualTo(NoticeOutcome.SENT));
    var sent = postmark.sentAbout(exchange.publicId());
    assertThat(sent).singleElement().satisfies(email -> {
      assertThat(email.to()).isEqualTo(SOME_EMAIL);
      assertThat(email.subject()).isEqualTo("Your Exchange needs your answer");
    });
    var matcher = SECRET.matcher(sent.getFirst().textBody());
    assertThat(matcher.find()).isTrue();
    assertThat(tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH))
      .containsExactly(ActionSecretHash.of(matcher.group(1)));
  }

  @Test
  void shouldEmailOnceWhenTheFinishedChangeIsDeliveredTwice() {
    // given
    var exchange = exchanges.save(uniqueFinishedExchange());
    send(exchange.publicId(), ExchangeStatus.FINISHED);
    await().atMost(PATIENCE).until(() -> notices.find(exchange.id(), NoticeKind.FINISHED).isPresent());

    // when
    send(exchange.publicId(), ExchangeStatus.FINISHED);

    // then
    assertThat(deadLetters.readFor(record -> exchange.publicId().toString().equals(record.key()), QUIET)).isEmpty();
    assertThat(postmark.sentAbout(exchange.publicId())).singleElement()
      .extracting(email -> email.subject()).isEqualTo("Your Exchange is finished");
    assertThat(tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH)).isEmpty();
  }

  // A failed send is retried with a new token; the old one stays valid, so two are stored and one notice recorded.
  @Test
  void shouldSendAgainWithANewTokenOncePostmarkIsBack() {
    // given
    var exchange = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
    postmark.stubUnavailableOnceMentioning(exchange.publicId().toString(), "m-recovered");

    // when
    send(exchange.publicId(), ExchangeStatus.AWAITING_APPROVAL);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED))
      .get().extracting(notice -> notice.messageId()).isEqualTo("m-recovered"));
    assertThat(postmark.sentAbout(exchange.publicId())).hasSize(2);
    assertThat(tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH)).hasSize(2);
  }

  @Test
  void shouldDeadLetterARefusedServerTokenAtOnceWithoutPostmarksAnswer() {
    // given
    var exchange = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
    postmark.stubSendErrorMentioning(exchange.publicId().toString(), 401, PostmarkAnswer.refused(10,
      "Bad or missing API token for a send to " + SOME_EMAIL));
    var before = deadLettersCounted();

    // when
    send(exchange.publicId(), ExchangeStatus.AWAITING_APPROVAL);

    // then
    var deadLetter = deadLetters.await(record -> exchange.publicId().toString().equals(record.key()), 1, PATIENCE);
    assertThat(deadLetter).hasSize(1);
    assertThat(deadLetter.getFirst().headers()).allSatisfy(header -> assertThat(new String(header.value(),
      StandardCharsets.UTF_8)).doesNotContain(SOME_EMAIL));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    assertThat(postmark.sentAbout(exchange.publicId())).hasSize(1);
    assertThat(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).isEmpty();
  }

  @Test
  void shouldDeadLetterAStatusChangeOfAnUnknownExchangeAtOnceAndCount() {
    // given
    var exchangeId = Exchange.newExchangeId();
    var before = deadLettersCounted();

    // when
    send(exchangeId, ExchangeStatus.FINISHED);

    // then
    assertThat(deadLetters.await(record -> exchangeId.toString().equals(record.key()), 1, PATIENCE)).hasSize(1);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    assertThat(postmark.sentAbout(exchangeId)).isEmpty();
  }

  // Postmark down: each attempt makes a new token and sends again; no notice is recorded, and the record is
  // dead-lettered once the attempts run out.
  @Test
  void shouldRetryAnUnavailableVendorThenDeadLetterAndCount() {
    // given
    var exchange = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
    postmark.stubSendErrorMentioning(exchange.publicId().toString(), 503, PostmarkAnswer.refused(100,
      "Maintenance"));
    var before = deadLettersCounted();

    // when
    send(exchange.publicId(), ExchangeStatus.AWAITING_APPROVAL);

    // then
    assertThat(deadLetters.await(record -> exchange.publicId().toString().equals(record.key()), 1, PATIENCE))
      .hasSize(1);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    assertThat(postmark.sentAbout(exchange.publicId())).hasSize(5);
    assertThat(tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH)).hasSize(5);
    assertThat(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).isEmpty();
  }

  @Test
  void shouldRecordAnInactiveRecipientWithoutRetrying() {
    // given
    var exchange = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
    postmark.stubSendErrorMentioning(exchange.publicId().toString(), 422, PostmarkAnswer.refused(406,
      "You tried to send to recipient(s) that have been marked as inactive."));

    // when
    send(exchange.publicId(), ExchangeStatus.AWAITING_APPROVAL);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED))
      .get().extracting(notice -> notice.outcome()).isEqualTo(NoticeOutcome.UNDELIVERABLE));
    assertThat(postmark.sentAbout(exchange.publicId())).hasSize(1);
  }

  @Test
  void shouldDeadLetterARecordThatIsNotJsonAtOnceAndCountIt() {
    // given
    var key = UUID.randomUUID().toString();
    var before = deadLettersCounted();

    // when
    producer.send(topic, key, "not json");

    // then
    assertThat(deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE)).hasSize(1);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
  }

  @Test
  void shouldDeadLetterAStatusChangeWithNoStatusAtOnce() {
    // given
    var exchangeId = Exchange.newExchangeId();
    var before = deadLettersCounted();

    // when
    producer.send(topic, exchangeId.toString(), objectMapper.writeValueAsString(
      new ExchangeStatusChangedEvent(exchangeId, null, Instant.now())));

    // then
    assertThat(deadLetters.await(record -> exchangeId.toString().equals(record.key()), 1, PATIENCE)).hasSize(1);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    assertThat(postmark.sentAbout(exchangeId)).isEmpty();
  }

  private void send(UUID exchangeId, ExchangeStatus status) {
    producer.send(topic, exchangeId.toString(), objectMapper.writeValueAsString(
      new ExchangeStatusChangedEvent(exchangeId, status, Instant.now())));
  }

  private double deadLettersCounted() {
    return meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", topic + EventRouting.DEAD_LETTER_SUFFIX)
      .count();
  }
}
