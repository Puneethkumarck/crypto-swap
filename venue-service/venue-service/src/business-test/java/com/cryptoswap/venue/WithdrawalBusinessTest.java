package com.cryptoswap.venue;

import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.aNewWithdrawCommand;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.INSUFFICIENT_BALANCE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_CANCELLED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_COMPLETED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_FAILURE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_PROCESSING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_TX_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.withdrawal;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.withdrawalRecord;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.stubs.binance.WithdrawHistoryStubDefinition;
import com.cryptoswap.venue.test.stubs.binance.WithdrawStubDefinition;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// exchange-service's view: it publishes WithdrawCommand on Kafka and reads WithdrawalSettledEvent,
// keyed by the Exchange ID (ADR-0014). Binance's withdraw and withdrawal-history endpoints are the
// WireMock stub; the confirmation poll asks the history every half second. The test profile claims a
// withdrawal for 7 s and retries a record five times over 16 s, the production shape scaled down,
// with a 1 s read timeout on Binance.
class WithdrawalBusinessTest extends BusinessTest {

  private static final String PREFIX = "test-";
  private static final String COMMANDS = PREFIX + VenueTopics.WITHDRAW_COMMANDS;
  private static final String DEAD_LETTERS = PREFIX + VenueTopics.WITHDRAW_COMMANDS_DLQ;
  private static final String RESULTS = PREFIX + VenueTopics.WITHDRAWAL_STATUS_NOTIFICATIONS;
  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final Duration CLAIM = Duration.ofSeconds(7);
  // Longer than the test profile's 1 s read timeout on Binance.
  private static final Duration LATE = Duration.ofSeconds(2);
  // Time lost between committing a claim and the request reaching the stub.
  private static final Duration MARGIN = Duration.ofMillis(500);

  private final BinanceStubs binance;
  private final KafkaTestClient kafka;
  private final JdbcTemplate jdbcTemplate;
  private final int managementPort;

  @Autowired
  WithdrawalBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    ApplicationContext context, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
    super(port, context);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(context.getEnvironment().getProperty("spring.cloud.stream.kafka.binder.brokers")),
      objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.managementPort = managementPort;
  }

  // Withdrawals left by other tests are polled too; Binance's history does not list them.
  @BeforeEach
  void listNothingForOtherWithdrawals() {
    binance.withdrawHistory().listsNothingForOtherWithdrawals();
  }

  @Test
  void shouldReportACompletedWithdrawalWithItsHashAndFeeKeyedByTheExchangeId() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.5");
    binance.stubWithdrawalAccepted(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.5"));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");

    // when
    binance.stubWithdrawHistory("ETH", withdrawalId.toString(), List.of(withdrawalRecord("ETH", "ETH",
      withdrawalId.toString(), "0.5", WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, "0.00123")));

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(results.getFirst().key()).isEqualTo(command.exchangeId().toString());
    assertThat(kafka.read(results.getFirst(), WithdrawalSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new WithdrawalSettledEvent(withdrawalId, command.exchangeId(), command.idempotencyReference(),
        new CryptoAmountResponse("0.5", Asset.ETH), SOME_RECIPIENT_ADDRESS, WithdrawalOutcome.COMPLETED,
        WITHDRAWAL_ID, WITHDRAWAL_TX_ID, new CryptoAmountResponse("0.00123", Asset.ETH), null, null));
    assertThat(sendsOf(withdrawalId)).hasSize(1);
  }

  @Test
  void shouldFailAWithdrawalBinanceRefuses() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.75");
    binance.stubWithdrawalRefused(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.75"), INSUFFICIENT_BALANCE);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 2);
    assertThat(results).hasSize(1);
    var withdrawalId = publicIdOf(command);
    assertThat(kafka.read(results.getFirst(), WithdrawalSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new WithdrawalSettledEvent(withdrawalId, command.exchangeId(), command.idempotencyReference(),
        new CryptoAmountResponse("0.75", Asset.ETH), SOME_RECIPIENT_ADDRESS, WithdrawalOutcome.FAILED, null, null,
        null, "Binance refused the withdrawal with 400 and code -4026", null));
    assertThat(sendsOf(withdrawalId)).hasSize(1);
  }

  @ParameterizedTest
  @CsvSource({WITHDRAWAL_CANCELLED + ",cancelled,0.61", WITHDRAWAL_REJECTED + ",rejected,0.62",
    WITHDRAWAL_FAILURE + ",failure,0.63"})
  void shouldFailAWithdrawalBinanceReportsFailed(int status, String name, String amount) {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, amount);
    binance.stubWithdrawalAccepted(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, amount));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");

    // when
    binance.stubWithdrawHistory("ETH", withdrawalId.toString(), List.of(withdrawalRecord("ETH", "ETH",
      withdrawalId.toString(), amount, status, null, null)));

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), WithdrawalSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new WithdrawalSettledEvent(withdrawalId, command.exchangeId(), command.idempotencyReference(),
        new CryptoAmountResponse(amount, Asset.ETH), SOME_RECIPIENT_ADDRESS, WithdrawalOutcome.FAILED, WITHDRAWAL_ID,
        null, null, "Binance reported the withdrawal %s (status %d)".formatted(name, status), null));
  }

  @Test
  void shouldParkAWithdrawalWhoseCompletionKeepsComingWithoutItsHash() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.65");
    binance.stubWithdrawalAccepted(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.65"));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");

    // when
    binance.stubWithdrawHistory("ETH", withdrawalId.toString(), List.of(withdrawalRecord("ETH", "ETH",
      withdrawalId.toString(), "0.65", WITHDRAWAL_COMPLETED, null, "0.00123")));

    // then
    awaitStatus(command, "CONFIRMATION_PARKED");
    assertThat(resultsIn(command, QUIET)).isEmpty();
  }

  @Test
  void shouldNotSendARequestRedeliveredAfterBinanceAcceptedIt() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.55");
    binance.stubWithdrawalAccepted(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.55"));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
    assertThat(sendsOf(withdrawalId)).hasSize(1);
    assertThat(resultsIn(command, Duration.ZERO)).isEmpty();
  }

  @Test
  void shouldSendTheSameRequestPublishedTwiceOnce() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.45");
    binance.stubWithdrawalAccepted(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.45"));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
    assertThat(sendsOf(withdrawalId)).hasSize(1);
  }

  // A send that times out keeps its claim; the redeliveries that meet it call Binance for nothing, and
  // the first after it ends looks the withdrawal up, finds it and sends nothing more.
  @Test
  void shouldLookUpAfterTheClaimAndNotSendAgainAWithdrawalBinanceTookLate() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.35");
    binance.withdraw().answersLateOnceThenRespondsWith(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.35"),
      LATE, new WithdrawResponse(WITHDRAWAL_ID));
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    var withdrawalId = awaitSendAttempted(command);

    // when
    binance.stubWithdrawHistory("ETH", withdrawalId.toString(), List.of(withdrawalRecord("ETH", "ETH",
      withdrawalId.toString(), "0.35", WITHDRAWAL_PROCESSING, null, null)));

    // then
    awaitStatus(command, "CONFIRMATION_TRIGGERED");
    var sends = sendsOf(withdrawalId);
    assertThat(sends).hasSize(1);
    var firstLookUp = lookUpsOf(withdrawalId).getFirst();
    assertThat(Duration.between(sends.getFirst().getLoggedDate().toInstant(),
      firstLookUp.getLoggedDate().toInstant())).isGreaterThan(CLAIM.minus(MARGIN));
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
  }

  // A send that times out and that Binance's history still does not list once the claim ended is
  // sent again, under the same withdrawOrderId (ADR-0022, Binance withdrawals).
  @Test
  void shouldSendAgainUnderTheSameIdAfterTheClaimWhenBinanceListsNone() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.3");
    binance.withdraw().answersLateOnceThenRespondsWith(withdrawal("ETH", "ETH", SOME_RECIPIENT_ADDRESS, "0.3"),
      LATE, new WithdrawResponse(WITHDRAWAL_ID));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var withdrawalId = awaitStatus(command, "CONFIRMATION_TRIGGERED");
    var sends = sendsOf(withdrawalId);
    assertThat(sends).hasSize(2);
    assertThat(lookUpsOf(withdrawalId)).isNotEmpty();
    assertThat(Duration.between(sends.get(0).getLoggedDate().toInstant(), sends.get(1).getLoggedDate().toInstant()))
      .isGreaterThan(CLAIM.minus(MARGIN));
  }

  @Test
  void shouldDeadLetterAWithdrawalWhileBinanceIsUnavailableSendingItOnce() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.25");
    binance.withdraw().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);
    binance.withdrawHistory().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLettersFor(command.exchangeId(), WAIT.multipliedBy(2))).hasSize(1);
    assertThat(resultsIn(command, QUIET)).isEmpty();
    var withdrawalId = publicIdOf(command);
    assertThat(sendsOf(withdrawalId)).hasSize(1);
    assertThat(sendsNamingAnotherWithdrawOrderIdThan(withdrawalId)).isEmpty();
    assertThat(deadLettersCounted()).isGreaterThan(0);
  }

  @Test
  void shouldDeadLetterAnInvalidCommandWithoutRecordingIt() {
    // given
    var exchangeId = UUID.randomUUID();
    var invalid = new WithdrawCommand(exchangeId, "withdrawal-" + exchangeId, Asset.ETH, new BigDecimal("0.5"),
      "not an address");

    // when
    kafka.send(COMMANDS, exchangeId.toString(), invalid);

    // then
    assertThat(deadLettersFor(exchangeId, WAIT)).hasSize(1);
    assertThat(Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from venue_withdrawal where exchange_id = ?", Integer.class, exchangeId.toString()))).isZero();
  }

  // The withdrawal's public ID once its status is the one given.
  private UUID awaitStatus(WithdrawCommand command, String status) {
    await().atMost(WAIT).pollInterval(Duration.ofMillis(200))
      .until(() -> status.equals(column(command, "status")));
    return publicIdOf(command);
  }

  // The withdrawal's public ID once a send of it was attempted.
  private UUID awaitSendAttempted(WithdrawCommand command) {
    await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
      .until(() -> column(command, "send_attempted_at") != null);
    return publicIdOf(command);
  }

  private @Nullable String column(WithdrawCommand command, String column) {
    return jdbcTemplate.query("select " + column + " from venue_withdrawal where idempotency_reference = ?",
      rows -> rows.next() ? rows.getString(1) : null, command.idempotencyReference());
  }

  private UUID publicIdOf(WithdrawCommand command) {
    return UUID.fromString(Objects.requireNonNull(column(command, "public_id")));
  }

  private List<ConsumerRecord<String, String>> resultsFor(WithdrawCommand command, int quietRounds) {
    var key = command.exchangeId().toString();
    kafka.recordsUntil(RESULTS, WAIT, found -> found.stream().anyMatch(record -> key.equals(record.key())));
    return resultsIn(command, QUIET.multipliedBy(quietRounds));
  }

  private List<ConsumerRecord<String, String>> resultsIn(WithdrawCommand command, Duration wait) {
    var key = command.exchangeId().toString();
    return kafka.records(RESULTS, wait).stream().filter(record -> key.equals(record.key())).toList();
  }

  private List<ConsumerRecord<String, String>> deadLettersFor(UUID exchangeId, Duration wait) {
    var key = exchangeId.toString();
    return kafka.recordsUntil(DEAD_LETTERS, wait,
      found -> found.stream().anyMatch(record -> key.equals(record.key()))).stream()
      .filter(record -> key.equals(record.key()))
      .toList();
  }

  // The sends Binance was asked for under the withdrawOrderId, in the order they came.
  private List<LoggedRequest> sendsOf(UUID withdrawalId) {
    return named(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(WithdrawStubDefinition.PATH))),
      withdrawalId);
  }

  // The history queries for the withdrawOrderId, in the order they came.
  private List<LoggedRequest> lookUpsOf(UUID withdrawalId) {
    return named(WireMockHolder.server().findAll(
      getRequestedFor(urlPathEqualTo(WithdrawHistoryStubDefinition.PATH))), withdrawalId);
  }

  private static List<LoggedRequest> named(List<LoggedRequest> requests, UUID withdrawalId) {
    return requests.stream()
      .filter(request -> withdrawalId.toString().equals(request.queryParameter("withdrawOrderId").firstValue()))
      .sorted(Comparator.comparing(request -> request.getLoggedDate().toInstant()))
      .toList();
  }

  // Sends that name another withdrawOrderId. Withdrawals of earlier tests are never sent again, so
  // every send in this test is of this withdrawal.
  private List<LoggedRequest> sendsNamingAnotherWithdrawOrderIdThan(UUID withdrawalId) {
    return WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(WithdrawStubDefinition.PATH))).stream()
      .filter(request -> !withdrawalId.toString().equals(request.queryParameter("withdrawOrderId").firstValue()))
      .toList();
  }

  // messaging.dlq.messages for the withdraw commands topic, from the Prometheus scrape, once it counts one.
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
