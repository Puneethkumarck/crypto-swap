package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_SCRIPT_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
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
import java.time.Duration;
import java.time.Instant;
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

    // when
    service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
    var assigned = repository.findByExchangeId(SOME_EXCHANGE_ID).orElseThrow();
    assertThat(assigned.assignedAt()).isBetween(before.minusSeconds(1), Instant.now());
    assertThat(assigned.claimedUntil()).isNull();
  }

  @Test
  void shouldAssignAFreeAddressWithoutAskingTheVendor() {
    // given
    repository.save(freeAddress(Asset.ETH, OTHER_ETH_ADDRESS));

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(assigned.address()).isEqualTo(OTHER_ETH_ADDRESS);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isZero();
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", OTHER_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
  }

  // The fill rolls back; its slot is released, and the Exchange's next request reuses the room.
  @Test
  void shouldNotRecordAnAddressTwiceAcrossAssetsAndReleaseItsSlot() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // when
    var failure = catchFailure(() -> service.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20));
    var rowsAfterFailure = storedRows();
    var retried = service.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20);

    // then
    assertThat(failure).isInstanceOf(DataIntegrityViolationException.class);
    assertThat(rowsAfterFailure).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
    assertThat(retried.address()).isEqualTo(OTHER_ETH_ADDRESS);
    assertThat(repository.countSlots(Asset.USDT_ERC20)).isEqualTo(1);
  }

  @Test
  void shouldReleaseTheSlotsOfFailedVendorCallsSoThePoolStaysUsable() {
    // given
    bitGo.stubCreateAddressFailingThen(BTC_ADDRESS_CALL, 3, HttpStatus.SERVICE_UNAVAILABLE, SOME_BTC_BECH32_ADDRESS);
    var failures = new ArrayList<Throwable>();

    // when
    for (int i = 0; i < 3; i++) {
      failures.add(catchFailure(() -> service.assign(UUID.randomUUID(), Asset.BTC)));
    }
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    assertThat(failures).hasSize(3)
      .allSatisfy(failure -> assertThat(failure).isInstanceOf(WalletServerException.class));
    assertThat(assigned.address()).isEqualTo(SOME_BTC_BECH32_ADDRESS);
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

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(assigned.id()).isEqualTo(abandoned.id());
    assertThat(assigned.address()).isEqualTo(SOME_ETH_ADDRESS);
    assertThat(repository.countSlots(Asset.ETH)).isEqualTo(1);
  }

  @Test
  void shouldHandAnotherExchangesAbandonedReservationOnWhenThePoolIsFull() {
    // given
    repository.save(heldAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS, UUID.randomUUID()));
    var abandoned = repository.save(abandonedSlot(Asset.BTC, OTHER_EXCHANGE_ID));
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS);

    // when
    var assigned = service.assign(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    assertThat(assigned.id()).isEqualTo(abandoned.id());
    assertThat(assigned.exchangeId()).isEqualTo(SOME_EXCHANGE_ID);
    assertThat(repository.findByExchangeId(OTHER_EXCHANGE_ID)).isEmpty();
    assertThat(repository.countSlots(Asset.BTC)).isEqualTo(2);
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
