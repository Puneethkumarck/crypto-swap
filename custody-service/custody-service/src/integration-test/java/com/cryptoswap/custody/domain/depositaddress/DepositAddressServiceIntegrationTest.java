package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_SCRIPT_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.CLAIM;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.abandonedSlot;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// Assignment on MySQL with BitGo on WireMock. Not @Transactional: the service commits its own
// transactions, and concurrent requests must see each other's commits. Each test counts the
// addresses asked of BitGo: ADR-0004 bounds them by the pool's slots.
class DepositAddressServiceIntegrationTest extends FullContextIntegrationTest {

  private static final Duration SLOW_VENDOR = Duration.ofMillis(500);

  private final DepositAddressService service;
  private final DepositAddressRepository repository;
  private final JdbcTemplate jdbcTemplate;
  private final BitGoStubs bitGo;

  private record StoredRow(String asset, String address, String exchangeId) {
  }

  private record Outcomes(List<DepositAddress> assigned, List<Throwable> refused) {
  }

  @Autowired
  DepositAddressServiceIntegrationTest(ObjectMapper objectMapper, DepositAddressService service,
    DepositAddressRepository repository, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.service = service;
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @BeforeEach
  void emptyThePools() {
    jdbcTemplate.update("DELETE FROM deposit_address");
  }

  @Test
  void shouldRecordWhichExchangeHoldsEachAddressAndWhen() {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var before = Instant.now();

    var expected = DepositAddress.reserveFor(Asset.ETH, SOME_EXCHANGE_ID, fixedAt(before), CLAIM)
      .fillIn(SOME_ETH_ADDRESS, fixedAt(before));

    // when
    service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
    assertThat(repository.findByExchangeId(SOME_EXCHANGE_ID).orElseThrow())
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "issuedAt", "assignedAt")
      .ignoringFields("id", "version")
      .isEqualTo(expected);
  }

  @Test
  void shouldAssignAFreeAddressWithoutAskingTheVendor() {
    // given
    var free = repository.save(freeAddress(Asset.ETH, OTHER_ETH_ADDRESS));
    var expected = free.assignTo(SOME_EXCHANGE_ID, fixedAt(Instant.now()));

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(assigned)
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "assignedAt")
      .ignoringFields("version")
      .isEqualTo(expected);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isZero();
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", OTHER_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
  }

  // The fill rolls back and its slot is released.
  @Test
  void shouldNotRecordAnAddressTwiceAcrossAssetsAndReleaseItsSlot() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, SOME_ETH_ADDRESS));
    service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // when
    var failure = catchFailure(() -> service.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20));

    // then
    assertThat(failure).isInstanceOf(DataIntegrityViolationException.class);
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
    assertThat(repository.countSlots(Asset.USDT_ERC20)).isZero();
  }

  // After a fill that rolled back, the Exchange's next request reuses the room.
  @Test
  void shouldAssignTheExchangeAnAddressAfterAFillThatRolledBack() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    service.assign(SOME_EXCHANGE_ID, Asset.ETH);
    catchFailure(() -> service.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20));
    var before = Instant.now();
    var expected = DepositAddress.reserveFor(Asset.USDT_ERC20, OTHER_EXCHANGE_ID, fixedAt(before), CLAIM)
      .fillIn(OTHER_ETH_ADDRESS, fixedAt(before));

    // when
    var retried = service.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20);

    // then
    assertThat(retried)
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "issuedAt", "assignedAt")
      .ignoringFields("id", "version")
      .isEqualTo(expected);
    assertThat(repository.countSlots(Asset.USDT_ERC20)).isEqualTo(1);
  }

  @Test
  void shouldReleaseTheSlotsOfFailedVendorCallsSoThePoolStaysUsable() {
    // given
    bitGo.stubCreateAddressFailingThen(BTC_ADDRESS_CALL, 3, HttpStatus.SERVICE_UNAVAILABLE, SOME_BTC_BECH32_ADDRESS);
    var failures = new ArrayList<Throwable>();
    for (int i = 0; i < 3; i++) {
      failures.add(catchFailure(() -> service.assign(UUID.randomUUID(), Asset.BTC)));
    }
    var before = Instant.now();
    var expected = DepositAddress.reserveFor(Asset.BTC, SOME_EXCHANGE_ID, fixedAt(before), CLAIM)
      .fillIn(SOME_BTC_BECH32_ADDRESS, fixedAt(before));

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    assertThat(failures).hasSize(3)
      .allSatisfy(failure -> assertThat(failure).isInstanceOf(WalletServerException.class));
    assertThat(assigned)
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "issuedAt", "assignedAt")
      .ignoringFields("id", "version")
      .isEqualTo(expected);
    assertThat(repository.countSlots(Asset.BTC)).isEqualTo(1);
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isEqualTo(4);
  }

  @Test
  void shouldGiveConcurrentRequestsForOneExchangeTheSameAddressAskingTheVendorOnce() throws Exception {
    // given
    bitGo.stubCreateAddressAfter(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS, SLOW_VENDOR);

    // when
    var outcomes = runTogether(List.of(
      () -> service.assign(SOME_EXCHANGE_ID, Asset.ETH),
      () -> service.assign(SOME_EXCHANGE_ID, Asset.ETH),
      () -> service.assign(SOME_EXCHANGE_ID, Asset.ETH)));

    // then
    assertThat(outcomes.refused()).isEmpty();
    assertThat(outcomes.assigned()).extracting(DepositAddress::address).containsOnly(SOME_ETH_ADDRESS).hasSize(3);
    assertThat(repository.countSlots(Asset.ETH)).isEqualTo(1);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isEqualTo(1);
  }

  @Test
  void shouldGiveTheLastSlotToOneOfTwoRacingExchangesAskingTheVendorOnce() throws Exception {
    // given
    bitGo.stubCreateAddresses(BTC_ADDRESS_CALL,
      List.of(SOME_BTC_LEGACY_ADDRESS, SOME_BTC_BECH32_ADDRESS, SOME_BTC_SCRIPT_ADDRESS));
    service.assign(UUID.randomUUID(), Asset.BTC);

    // when
    var outcomes = runTogether(List.of(
      () -> service.assign(SOME_EXCHANGE_ID, Asset.BTC),
      () -> service.assign(OTHER_EXCHANGE_ID, Asset.BTC)));

    // then
    assertThat(outcomes.assigned()).hasSize(1);
    assertThat(outcomes.refused()).singleElement().isInstanceOf(DepositAddressPoolEmptyException.class);
    assertThat(repository.countSlots(Asset.BTC)).isEqualTo(2);
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isEqualTo(2);
  }

  @Test
  void shouldRefuseOneOfTwoConcurrentRequestsForOneExchangeWithDifferentAssetsBeforeAskingTheVendor()
    throws Exception {
    // given
    bitGo.stubCreateAddressAfter(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS, SLOW_VENDOR);
    bitGo.stubCreateAddressAfter(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS, SLOW_VENDOR);

    // when
    var outcomes = runTogether(List.of(
      () -> service.assign(SOME_EXCHANGE_ID, Asset.ETH),
      () -> service.assign(SOME_EXCHANGE_ID, Asset.BTC)));

    // then
    assertThat(outcomes.assigned()).hasSize(1);
    assertThat(outcomes.refused()).singleElement().isInstanceOf(IdempotencyException.class);
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM deposit_address", Long.class)).isEqualTo(1);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL) + bitGo.createAddressRequests(BTC_ADDRESS_CALL))
      .isEqualTo(1);
  }

  // The request that made the reservation died before filling it in; its Exchange asks again.
  @Test
  void shouldReuseTheExchangesAbandonedReservation() {
    // given
    var abandoned = repository.save(abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID));
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var now = fixedAt(Instant.now());
    var expected = abandoned.claimFor(SOME_EXCHANGE_ID, now, CLAIM).fillIn(SOME_ETH_ADDRESS, now);

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(assigned)
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "issuedAt", "assignedAt")
      .ignoringFields("version")
      .isEqualTo(expected);
    assertThat(repository.countSlots(Asset.ETH)).isEqualTo(1);
  }

  @Test
  void shouldHandAnotherExchangesAbandonedReservationOnWhenThePoolIsFull() {
    // given
    repository.save(heldAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS, UUID.randomUUID()));
    var abandoned = repository.save(abandonedSlot(Asset.BTC, OTHER_EXCHANGE_ID));
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS);
    var now = fixedAt(Instant.now());
    var expected = abandoned.claimFor(SOME_EXCHANGE_ID, now, CLAIM).fillIn(SOME_BTC_BECH32_ADDRESS, now);

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    assertThat(assigned)
      .usingRecursiveComparison()
      .withEqualsForFields(DepositAddressServiceIntegrationTest::writtenDuringTheTest, "issuedAt", "assignedAt")
      .ignoringFields("version")
      .isEqualTo(expected);
    assertThat(repository.findByExchangeId(OTHER_EXCHANGE_ID)).isEmpty();
    assertThat(repository.countSlots(Asset.BTC)).isEqualTo(2);
  }

  // The service reads the system clock; the expected object holds the time the test started.
  // MySQL may round a stored instant, hence the second either side. Takes Objects to fit the
  // comparison's BiPredicate<?, ?>.
  private static boolean writtenDuringTheTest(Object actual, Object testStart) {
    return actual instanceof Instant written && testStart instanceof Instant start
      && !written.isBefore(start.minusSeconds(1)) && !written.isAfter(Instant.now().plusSeconds(1));
  }

  private static Clock fixedAt(Instant instant) {
    return Clock.fixed(instant, ZoneOffset.UTC);
  }

  private static Throwable catchFailure(Runnable call) {
    try {
      call.run();
    } catch (RuntimeException e) {
      return e;
    }
    throw new AssertionError("The assignment did not fail");
  }

  private Outcomes runTogether(List<Callable<DepositAddress>> calls) throws Exception {
    var start = new CountDownLatch(1);
    var assigned = new ArrayList<DepositAddress>();
    var refused = new ArrayList<Throwable>();
    try (var executor = Executors.newFixedThreadPool(calls.size())) {
      var futures = new ArrayList<Future<DepositAddress>>();
      for (var call : calls) {
        futures.add(executor.submit(() -> {
          start.await();
          return call.call();
        }));
      }
      start.countDown();
      for (var future : futures) {
        try {
          assigned.add(future.get(30, TimeUnit.SECONDS));
        } catch (ExecutionException e) {
          refused.add(e.getCause());
        }
      }
    }
    return new Outcomes(assigned, refused);
  }

  private List<StoredRow> storedRows() {
    return jdbcTemplate.query("SELECT asset, address, exchange_id FROM deposit_address ORDER BY issued_at",
      (row, index) -> new StoredRow(row.getString("asset"), row.getString("address"), row.getString("exchange_id")));
  }
}
