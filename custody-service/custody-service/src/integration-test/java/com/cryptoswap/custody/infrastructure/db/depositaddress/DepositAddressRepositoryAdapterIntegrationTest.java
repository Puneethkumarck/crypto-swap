package com.cryptoswap.custody.infrastructure.db.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_SCRIPT_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.THIRD_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.AssignDepositAddressHandler;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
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
import org.springframework.jdbc.core.JdbcTemplate;

class DepositAddressRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final AssignDepositAddressHandler handler;
  private final DepositAddressRepository repository;
  private final JdbcTemplate jdbcTemplate;
  private final BitGoStubs bitGo;

  private record StoredRow(String asset, String address, String exchangeId) {
  }

  @Autowired
  DepositAddressRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, AssignDepositAddressHandler handler,
    DepositAddressRepository repository, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.handler = handler;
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
    handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
    var assignedAt = repository.findByExchangeId(SOME_EXCHANGE_ID).map(DepositAddress::assignedAt).orElseThrow();
    assertThat(assignedAt).isBetween(before.minusSeconds(1), Instant.now());
  }

  @Test
  void shouldReadBackWhatItSaved() {
    // given
    var saved = repository.save(freeAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS));

    // when
    var free = repository.findFree(Asset.BTC);

    // then
    assertThat(free).get().usingRecursiveComparison().ignoringFields("issuedAt").isEqualTo(saved);
    assertThat(repository.countIssued(Asset.BTC)).isEqualTo(1);
    assertThat(repository.countHeld(Asset.BTC)).isZero();
  }

  @Test
  void shouldAssignAFreeAddressWithoutAskingTheVendor() {
    // given
    repository.save(freeAddress(Asset.ETH, OTHER_ETH_ADDRESS));

    // when
    var assigned = handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(assigned.address()).isEqualTo(OTHER_ETH_ADDRESS);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isZero();
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", OTHER_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
  }

  @Test
  void shouldNotRecordAnAddressTwiceAcrossAssets() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, SOME_ETH_ADDRESS));
    handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // when / then
    assertThatThrownBy(() -> handler.assign(OTHER_EXCHANGE_ID, Asset.USDT_ERC20))
      .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(storedRows()).containsExactly(new StoredRow("ETH", SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString()));
  }

  @Test
  void shouldGiveConcurrentRequestsForOneExchangeTheSameAddress() throws Exception {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS, THIRD_ETH_ADDRESS));

    // when
    var outcomes = runTogether(List.of(
      () -> handler.assign(SOME_EXCHANGE_ID, Asset.ETH),
      () -> handler.assign(SOME_EXCHANGE_ID, Asset.ETH),
      () -> handler.assign(SOME_EXCHANGE_ID, Asset.ETH)));

    // then
    var addresses = new ArrayList<String>();
    for (var outcome : outcomes) {
      addresses.add(outcome.get().address());
    }
    assertThat(addresses).containsOnly(SOME_ETH_ADDRESS).hasSize(3);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isEqualTo(1);
    assertThat(repository.countHeld(Asset.ETH)).isEqualTo(1);
  }

  @Test
  void shouldGiveTheLastSlotToOneOfTwoRacingExchanges() throws Exception {
    // given
    bitGo.stubCreateAddresses(BTC_ADDRESS_CALL,
      List.of(SOME_BTC_LEGACY_ADDRESS, SOME_BTC_BECH32_ADDRESS, SOME_BTC_SCRIPT_ADDRESS));
    handler.assign(UUID.randomUUID(), Asset.BTC);

    // when
    var outcomes = runTogether(List.of(
      () -> handler.assign(SOME_EXCHANGE_ID, Asset.BTC),
      () -> handler.assign(OTHER_EXCHANGE_ID, Asset.BTC)));

    // then
    var assigned = 0;
    var refused = 0;
    for (var outcome : outcomes) {
      try {
        outcome.get();
        assigned++;
      } catch (ExecutionException e) {
        assertThat(e.getCause()).isInstanceOf(DepositAddressPoolEmptyException.class);
        refused++;
      }
    }
    assertThat(List.of(assigned, refused)).containsExactly(1, 1);
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isEqualTo(2);
    assertThat(repository.countHeld(Asset.BTC)).isEqualTo(2);
  }

  private List<Future<DepositAddress>> runTogether(List<Callable<DepositAddress>> calls) throws Exception {
    var start = new CountDownLatch(1);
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
          future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
          // examined by the test
        }
      }
      return futures;
    }
  }

  private List<StoredRow> storedRows() {
    return jdbcTemplate.query("SELECT asset, address, exchange_id FROM deposit_address ORDER BY issued_at",
      (row, index) -> new StoredRow(row.getString("asset"), row.getString("address"), row.getString("exchange_id")));
  }
}
