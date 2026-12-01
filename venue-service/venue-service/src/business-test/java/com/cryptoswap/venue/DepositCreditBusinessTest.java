package com.cryptoswap.venue;

import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.PENDING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.SUCCESS;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.absentFor;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.answerFor;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.deposit;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

// exchange-service's view: it publishes WatchDepositCommand on Kafka and reads DepositCreditedEvent,
// keyed by the Exchange ID (ADR-0014). Binance's deposit history is the WireMock stub, polled every
// half second in the test profile.
class DepositCreditBusinessTest extends BusinessTest {

  private static final String PREFIX = "test-";
  private static final String COMMANDS = PREFIX + VenueTopics.WATCH_DEPOSIT_COMMANDS;
  private static final String DEAD_LETTERS = PREFIX + VenueTopics.WATCH_DEPOSIT_COMMANDS_DLQ;
  private static final String RESULTS = PREFIX + VenueTopics.DEPOSIT_WATCH_STATUS_NOTIFICATIONS;
  private static final Duration WAIT = Duration.ofSeconds(20);
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final String HISTORY_PATH = "/sapi/v1/capital/deposit/hisrec";

  private final BinanceStubs binance;
  private final KafkaTestClient kafka;
  private final JdbcTemplate jdbcTemplate;
  private final int managementPort;

  @Autowired
  DepositCreditBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    ApplicationContext context, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
    super(port, context);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(context.getEnvironment().getProperty("spring.cloud.stream.kafka.binder.brokers")),
      objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.managementPort = managementPort;
  }

  // Watches left open by other tests are polled too; their transactions are simply not credited.
  @BeforeEach
  void listNothingForOtherTransactions() {
    binance.depositHistory().listsNothingForOtherTransactions();
  }

  @Test
  void shouldReportACreditKeyedByTheExchangeId() {
    // given
    var command = command(Asset.USDT);
    binance.stubDepositHistory("USDT", command.transactionHash(),
      List.of(deposit("USDT", "ETH", command.transactionHash(), SUCCESS, "1250.5")));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(results.getFirst().key()).isEqualTo(command.exchangeId().toString());
    var event = kafka.read(results.getFirst(), DepositCreditedEvent.class);
    assertThat(event)
      .usingRecursiveComparison().ignoringFields("creditedAt")
      .isEqualTo(new DepositCreditedEvent(publicIdOf(command), command.exchangeId(),
        command.idempotencyReference(), Asset.USDT, command.transactionHash(),
        new CryptoAmountResponse("1250.5", Asset.USDT), null));
  }

  @Test
  void shouldReportALateCreditWhenItHappens() {
    // given
    var command = command(Asset.ETH);
    var hash = command.transactionHash();
    binance.scriptDepositHistory("ETH", hash, List.of(
      absentFor(1),
      answerFor(2, deposit("ETH", "ETH", hash, PENDING, "0.75")),
      answerFor(1, deposit("ETH", "ETH", hash, SUCCESS, "0.75"))));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), DepositCreditedEvent.class).amount())
      .isEqualTo(new CryptoAmountResponse("0.75", Asset.ETH));
    assertThat(historyRequestsFor(hash)).isGreaterThanOrEqualTo(4);
  }

  @Test
  void shouldStartNoSecondWatchForARedeliveredRequest() {
    // given
    var command = command(Asset.BTC);
    var hash = command.transactionHash();
    binance.scriptDepositHistory("BTC", hash, List.of(
      answerFor(6, deposit("BTC", "BTC", hash, PENDING, "0.01")),
      answerFor(1, deposit("BTC", "BTC", hash, SUCCESS, "0.01"))));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(resultsFor(command, 2)).hasSize(1);
    assertThat(watchesWithReference(command.idempotencyReference())).isEqualTo(1);
  }

  @Test
  void shouldPublishNoSecondCreditForARequestRedeliveredAfterTheCredit() {
    // given
    var command = command(Asset.USDC);
    binance.stubDepositHistory("USDC", command.transactionHash(),
      List.of(deposit("USDC", "ETH", command.transactionHash(), SUCCESS, "99.99")));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    assertThat(resultsFor(command, 1)).hasSize(1);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(resultsFor(command, 2)).hasSize(1);
    assertThat(watchesWithReference(command.idempotencyReference())).isEqualTo(1);
  }

  @Test
  void shouldDeadLetterAReferenceReusedForAnotherDeposit() {
    // given
    var command = command(Asset.ETH);
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var reused = new WatchDepositCommand(command.exchangeId(), command.idempotencyReference(), Asset.ETH,
      "0x" + "ab".repeat(32));

    // when
    kafka.send(COMMANDS, reused.exchangeId().toString(), reused);

    // then
    assertThat(deadLettersFor(reused.exchangeId())).hasSize(1);
    assertThat(watchesWithReference(command.idempotencyReference())).isEqualTo(1);
    assertThat(deadLettersCounted()).isPositive();
  }

  @Test
  void shouldDeadLetterAnInvalidCommandAtOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var missingHash = "{\"exchangeId\":\"%s\",\"idempotencyReference\":\"ref-%s\",\"asset\":\"ETH\"}".formatted(
      exchangeId, exchangeId);

    // when
    kafka.sendRaw(COMMANDS, exchangeId.toString(), missingHash);

    // then
    assertThat(deadLettersFor(exchangeId)).hasSize(1);
    assertThat(watchesWithReference("ref-" + exchangeId)).isZero();
  }

  @Test
  void shouldDeadLetterABodyThatIsNotJson() {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    kafka.sendRaw(COMMANDS, exchangeId.toString(), "not json");

    // then
    assertThat(deadLettersFor(exchangeId)).hasSize(1);
  }

  private static WatchDepositCommand command(Asset asset) {
    var exchangeId = UUID.randomUUID();
    var hash = asset == Asset.BTC
      ? UUID.randomUUID().toString().replace("-", "").repeat(2)
      : "0x" + UUID.randomUUID().toString().replace("-", "").repeat(2);
    return new WatchDepositCommand(exchangeId, "sweep-" + exchangeId, asset, hash);
  }

  // Waits for the number of results for the command's Exchange, then reads a little longer, so a
  // second result that should not come has its chance.
  private List<ConsumerRecord<String, String>> resultsFor(WatchDepositCommand command, int quietRounds) {
    var key = command.exchangeId().toString();
    kafka.recordsUntil(RESULTS, WAIT, found -> found.stream().anyMatch(record -> key.equals(record.key())));
    return kafka.records(RESULTS, QUIET.multipliedBy(quietRounds)).stream()
      .filter(record -> key.equals(record.key()))
      .toList();
  }

  private List<ConsumerRecord<String, String>> deadLettersFor(UUID exchangeId) {
    var key = exchangeId.toString();
    return kafka.recordsUntil(DEAD_LETTERS, WAIT,
      found -> found.stream().anyMatch(record -> key.equals(record.key()))).stream()
      .filter(record -> key.equals(record.key()))
      .toList();
  }

  private int historyRequestsFor(String hash) {
    return WireMockHolder.server().findAll(getRequestedFor(urlPathEqualTo(HISTORY_PATH))).stream()
      .filter(request -> hash.equals(request.queryParameter("txId").firstValue()))
      .toList().size();
  }

  private UUID publicIdOf(WatchDepositCommand command) {
    return UUID.fromString(Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select public_id from deposit_watch where idempotency_reference = ?", String.class,
      command.idempotencyReference())));
  }

  private int watchesWithReference(String reference) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from deposit_watch where idempotency_reference = ?", Integer.class, reference));
  }

  // messaging.dlq.messages for the commands topic, from the Prometheus scrape, once it counts one.
  private double deadLettersCounted() {
    var line = "messaging_dlq_messages_total{queue=\"" + COMMANDS + "\"}";
    try (var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      var request = HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + "/actuator/prometheus"))
        .GET().build();
      return await().atMost(WAIT).pollInterval(Duration.ofMillis(500)).until(
        () -> http.send(request, BodyHandlers.ofString()).body().lines()
          .filter(candidate -> candidate.startsWith(line))
          .map(candidate -> Double.parseDouble(candidate.substring(candidate.lastIndexOf(' ') + 1)))
          .findFirst().orElse(0.0),
        value -> value > 0);
    }
  }
}
