package com.cryptoswap.venue;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.aNewPlaceVenueOrderCommand;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.BTC_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.ETH_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.NEW_ORDER_REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.ORDER_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.TRADING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.buy;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.exchangeInfoOf;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.fill;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.found;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.placed;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.sell;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.trade;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.VenueOrderOutcome;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.venueorder.VenueOrderRepository;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Clock;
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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// exchange-service's view: it publishes PlaceVenueOrderCommand on Kafka and reads VenueOrderSettledEvent,
// keyed by the Exchange ID (ADR-0014). Binance's order endpoints are the WireMock stub. The test profile
// claims an order for 3 s and retries a record five times over 8 s, the production shape scaled down.
class VenueOrderBusinessTest extends BusinessTest {

  private static final String PREFIX = "test-";
  private static final String COMMANDS = PREFIX + VenueTopics.PLACE_ORDER_COMMANDS;
  private static final String DEAD_LETTERS = PREFIX + VenueTopics.PLACE_ORDER_COMMANDS_DLQ;
  private static final String RESULTS = PREFIX + VenueTopics.VENUE_ORDER_STATUS_NOTIFICATIONS;
  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final Duration CLAIM = Duration.ofSeconds(3);
  private static final String ORDER_PATH = "/api/v3/order";
  private static final String VENUE_ORDER_REFERENCE = Long.toString(ORDER_ID);

  private final BinanceStubs binance;
  private final KafkaTestClient kafka;
  private final JdbcTemplate jdbcTemplate;
  private final VenueOrderRepository orders;
  private final int managementPort;

  @Autowired
  VenueOrderBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    ApplicationContext context, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate, VenueOrderRepository orders) {
    super(port, context);
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(context.getEnvironment().getProperty("spring.cloud.stream.kafka.binder.brokers")),
      objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.orders = orders;
    this.managementPort = managementPort;
  }

  @BeforeEach
  void stubMarkets() {
    binance.stubExchangeInfo(ETH_USDT.symbol(), exchangeInfoOf(ETH_USDT, TRADING));
    binance.stubExchangeInfo(BTC_USDT.symbol(), exchangeInfoOf(BTC_USDT, TRADING));
    binance.stubNoOtherOrders();
  }

  private static CryptoAmountResponse eth(String value) {
    return new CryptoAmountResponse(value, Asset.ETH);
  }

  private static CryptoAmountResponse usdt(String value) {
    return new CryptoAmountResponse(value, Asset.USDT);
  }

  private void stubFilledSale(String quantity, String proceeds) {
    binance.stubOrder(sell(ETH_USDT, quantity), placed(ETH_USDT, "SELL", "FILLED", quantity, proceeds,
      fill("3000.00000000", "0.25000000", "0.75000000", "USDT"),
      fill("3001.00000000", "0.25000000", "0.75012500", "USDT")));
  }

  @Test
  void shouldReportAFilledOrderKeyedByTheExchangeId() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    stubFilledSale("0.5", "1500.25000000");

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(results.getFirst().key()).isEqualTo(command.exchangeId().toString());
    assertThat(kafka.read(results.getFirst(), VenueOrderSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new VenueOrderSettledEvent(publicIdOf(command), command.exchangeId(),
        command.idempotencyReference(), Asset.ETH, Asset.USDT, eth("0.5"), VenueOrderOutcome.COMPLETED,
        VENUE_ORDER_REFERENCE, eth("0.5"), eth("0"), usdt("1500.25"), usdt("1.500125"), "3000.5", null, null));
  }

  @Test
  void shouldReportAPartFillWithItsUnfilledRemainder() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "2", Asset.USDT);
    binance.stubOrder(sell(ETH_USDT, "2"), placed(ETH_USDT, "SELL", "EXPIRED", "1.20000000", "3600.00000000",
      fill("3000.00000000", "1.20000000", "3.60000000", "USDT")));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), VenueOrderSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new VenueOrderSettledEvent(publicIdOf(command), command.exchangeId(),
        command.idempotencyReference(), Asset.ETH, Asset.USDT, eth("2"), VenueOrderOutcome.COMPLETED,
        VENUE_ORDER_REFERENCE, eth("1.2"), eth("0.8"), usdt("3600"), usdt("3.6"), "3000", null, null));
  }

  @Test
  void shouldSpendTheQuoteAssetAndReportWhatWasNotSpent() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.USDT, "1000", Asset.BTC);
    binance.stubOrder(buy(BTC_USDT, "1000"), placed(BTC_USDT, "BUY", "EXPIRED", "0.01200000", "600.00000000",
      fill("50000.00000000", "0.01200000", "0.00001200", "BTC")));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), VenueOrderSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new VenueOrderSettledEvent(publicIdOf(command), command.exchangeId(),
        command.idempotencyReference(), Asset.USDT, Asset.BTC, usdt("1000"), VenueOrderOutcome.COMPLETED,
        VENUE_ORDER_REFERENCE, usdt("600"), usdt("400"), new CryptoAmountResponse("0.012", Asset.BTC),
        new CryptoAmountResponse("0.000012", Asset.BTC), "0.00002", null, null));
  }

  @Test
  void shouldFailAnOrderBinanceRejects() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.75", Asset.USDT);
    binance.stubRejectedOrder(sell(ETH_USDT, "0.75"), NEW_ORDER_REJECTED);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 2);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), VenueOrderSettledEvent.class))
      .usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(new VenueOrderSettledEvent(publicIdOf(command), command.exchangeId(),
        command.idempotencyReference(), Asset.ETH, Asset.USDT, eth("0.75"), VenueOrderOutcome.FAILED, null, null,
        null, null, null, null, "Binance refused the order with 400 and code -2010", null));
    assertThat(placementsOf(publicIdOf(command))).hasSize(1);
  }

  @Test
  void shouldNotPlaceARequestRedeliveredAfterItSettled() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    stubFilledSale("0.5", "1500.25000000");
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    resultsFor(command, 1);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(resultsFor(command, 2)).hasSize(1);
    assertThat(placementsOf(publicIdOf(command))).hasSize(1);
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
  }

  @Test
  void shouldPlaceTheSameRequestPublishedTwiceOnce() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    stubFilledSale("0.5", "1500.25000000");

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(resultsFor(command, 3)).hasSize(1);
    assertThat(placementsOf(publicIdOf(command))).hasSize(1);
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
  }

  @Test
  void shouldSettleAnOrderInFlightFromBinancesRecordWithoutPlacingItAgain() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    var seeded = seedAttemptedOrder(command, Clock.offset(Clock.systemUTC(), CLAIM.negated().multipliedBy(2)));
    var clientOrderId = seeded.publicId().toString();
    binance.stubFoundOrder(ETH_USDT.symbol(), clientOrderId,
      found(ETH_USDT, clientOrderId, "SELL", "FILLED", "0.50000000", "1500.25000000"),
      List.of(trade(ETH_USDT, "3000.00000000", "0.50000000", "1500.25000000", "1.50012500", "USDT")));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(kafka.read(results.getFirst(), VenueOrderSettledEvent.class).outcome())
      .isEqualTo(VenueOrderOutcome.COMPLETED);
    assertThat(placementsOf(seeded.publicId())).isEmpty();
  }

  // A delivery died after asking Binance to place the order, holding its claim. The redeliveries that
  // meet the claim are retried, and the first after it ends looks the order up; nothing is
  // dead-lettered.
  @Test
  void shouldCompleteFromBinancesRecordOnceTheClaimOfADeadDeliveryEnds() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    var seeded = seedAttemptedOrder(command, Clock.systemUTC());
    var clientOrderId = seeded.publicId().toString();
    binance.stubFoundOrder(ETH_USDT.symbol(), clientOrderId,
      found(ETH_USDT, clientOrderId, "SELL", "FILLED", "0.50000000", "1500.25000000"),
      List.of(trade(ETH_USDT, "3000.00000000", "0.50000000", "1500.25000000", "1.50012500", "USDT")));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    var results = resultsFor(command, 1);
    assertThat(results).hasSize(1);
    assertThat(placementsOf(seeded.publicId())).isEmpty();
    assertThat(deadLettersFor(command.exchangeId(), QUIET)).isEmpty();
  }

  @Test
  void shouldDeadLetterAnOrderWhileBinanceIsUnavailableUsingOneClientOrderId() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.25", Asset.USDT);
    binance.newOrder().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLettersFor(command.exchangeId(), WAIT)).hasSize(1);
    assertThat(kafka.records(RESULTS, QUIET).stream()
      .filter(record -> command.exchangeId().toString().equals(record.key()))).isEmpty();
    var publicId = publicIdOf(command);
    assertThat(placementsOf(publicId)).hasSize(5);
    assertThat(orderRequestsNamingAnotherClientOrderIdThan(publicId)).isEmpty();
    assertThat(deadLettersCounted()).isGreaterThan(0);
  }

  // An order recorded under the command's reference whose placement was attempted, with a claim taken
  // at the clock's time.
  private VenueOrder seedAttemptedOrder(PlaceVenueOrderCommand command, Clock clock) {
    var request = new PlaceVenueOrder(command.exchangeId(), command.idempotencyReference(),
      new CryptoAmount(command.amount(), com.cryptoswap.venue.domain.common.model.Asset.ETH),
      com.cryptoswap.venue.domain.common.model.Asset.USDT);
    var recorded = orders.save(VenueOrder.createNew(request, clock, CLAIM));
    return orders.save(recorded.recordPlacementAttempt(clock, CLAIM).venueOrder());
  }

  private List<ConsumerRecord<String, String>> resultsFor(PlaceVenueOrderCommand command, int quietRounds) {
    var key = command.exchangeId().toString();
    kafka.recordsUntil(RESULTS, WAIT, found -> found.stream().anyMatch(record -> key.equals(record.key())));
    return kafka.records(RESULTS, QUIET.multipliedBy(quietRounds)).stream()
      .filter(record -> key.equals(record.key()))
      .toList();
  }

  private List<ConsumerRecord<String, String>> deadLettersFor(UUID exchangeId, Duration wait) {
    var key = exchangeId.toString();
    return kafka.recordsUntil(DEAD_LETTERS, wait,
      found -> found.stream().anyMatch(record -> key.equals(record.key()))).stream()
      .filter(record -> key.equals(record.key()))
      .toList();
  }

  // The placements Binance was asked for under the client order ID.
  private List<LoggedRequest> placementsOf(UUID publicId) {
    return WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(ORDER_PATH))).stream()
      .filter(request -> publicId.toString().equals(request.queryParameter("newClientOrderId").firstValue()))
      .toList();
  }

  // Order placements and look-ups that name a client order ID other than the order's own.
  private List<LoggedRequest> orderRequestsNamingAnotherClientOrderIdThan(UUID publicId) {
    return WireMockHolder.server().findAll(anyRequestedFor(urlPathEqualTo(ORDER_PATH))).stream()
      .filter(request -> {
        var placed = request.queryParameter("newClientOrderId");
        var asked = request.queryParameter("origClientOrderId");
        var named = placed.isPresent() ? placed.firstValue() : asked.firstValue();
        return !publicId.toString().equals(named);
      })
      .toList();
  }

  private UUID publicIdOf(PlaceVenueOrderCommand command) {
    return UUID.fromString(Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select public_id from venue_order where idempotency_reference = ?", String.class,
      command.idempotencyReference())));
  }

  // messaging.dlq.messages for the order commands topic, from the Prometheus scrape, once it counts one.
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
