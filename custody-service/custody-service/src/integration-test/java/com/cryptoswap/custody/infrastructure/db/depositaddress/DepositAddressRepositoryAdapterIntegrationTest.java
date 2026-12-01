package com.cryptoswap.custody.infrastructure.db.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.CLAIM;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ISSUED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.abandonedSlot;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.reservedSlot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

// Each test rolls back. The flows that need committed state across threads are in
// DepositAddressServiceIntegrationTest.
@Transactional
class DepositAddressRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final DepositAddressRepository repository;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  DepositAddressRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, DepositAddressRepository repository,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  // Inside the test's transaction, so rows other test classes committed come back on rollback.
  @BeforeEach
  void startFromEmptyPools() {
    jdbcTemplate.update("DELETE FROM deposit_address");
  }

  @Test
  void shouldReadBackWhatItSaved() {
    // given
    var saved = repository.save(freeAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS));

    // when
    var free = repository.findFree(Asset.BTC);

    // then
    assertThat(free).get().usingRecursiveComparison().ignoringFields("issuedAt").isEqualTo(saved);
    assertThat(repository.findById(saved.id())).get().usingRecursiveComparison().ignoringFields("issuedAt")
      .isEqualTo(saved);
    assertThat(repository.countSlots(Asset.BTC)).isEqualTo(1);
    assertThat(repository.countHeld(Asset.BTC)).isZero();
  }

  @Test
  void shouldFindTheAddressAnExchangeHolds() {
    // given
    var saved = repository.save(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID));

    // when
    var held = repository.findByExchangeId(SOME_EXCHANGE_ID);

    // then
    assertThat(held).get().usingRecursiveComparison().ignoringFields("issuedAt", "assignedAt").isEqualTo(saved);
    assertThat(repository.countHeld(Asset.ETH)).isEqualTo(1);
    assertThat(repository.findFree(Asset.ETH)).isEmpty();
  }

  @Test
  void shouldCountAReservationAsASlotHeldWithoutOfferingItAsFree() {
    // given
    var saved = repository.save(reservedSlot(Asset.ETH, SOME_EXCHANGE_ID));

    // when
    var reserved = repository.findByExchangeId(SOME_EXCHANGE_ID);

    // then
    assertThat(reserved).get().usingRecursiveComparison().isEqualTo(saved);
    assertThat(saved.claimedUntil()).isEqualTo(ASSIGNED_AT.plus(CLAIM));
    assertThat(repository.findFree(Asset.ETH)).isEmpty();
    assertThat(repository.countSlots(Asset.ETH)).isEqualTo(1);
    assertThat(repository.countHeld(Asset.ETH)).isEqualTo(1);
  }

  @Test
  void shouldFindAReservationWhoseClaimHasEnded() {
    // given
    var abandoned = repository.save(abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID));
    repository.save(reservedSlot(Asset.ETH, OTHER_EXCHANGE_ID));
    repository.save(abandonedSlot(Asset.BTC, UUID.randomUUID()));
    var claimEnd = ISSUED_AT.plus(CLAIM);

    // when
    var beforeTheEnd = repository.findAbandoned(Asset.ETH, claimEnd.minusMillis(1));
    var atTheEnd = repository.findAbandoned(Asset.ETH, claimEnd);

    // then
    assertThat(beforeTheEnd).isEmpty();
    assertThat(atTheEnd).get().usingRecursiveComparison().isEqualTo(abandoned);
  }

  @Test
  void shouldDeleteAReleasedReservation() {
    // given
    var reserved = repository.save(reservedSlot(Asset.ETH, SOME_EXCHANGE_ID));

    // when
    repository.delete(reserved);

    // then
    assertThat(repository.findById(reserved.id())).isEmpty();
    assertThat(repository.countSlots(Asset.ETH)).isZero();
  }

  // A row read before the lock must not be served again from the persistence context: the
  // assignment's second lookup has to see what a concurrent request committed meanwhile.
  @Test
  void shouldReadRowsAgainOnceThePoolIsLocked() {
    // given
    var reserved = repository.save(reservedSlot(Asset.ETH, SOME_EXCHANGE_ID));
    repository.findByExchangeId(SOME_EXCHANGE_ID);
    jdbcTemplate.update("UPDATE deposit_address SET address = ?, claimed_until = NULL, version = version + 1 "
      + "WHERE id = ?", SOME_ETH_ADDRESS, reserved.id().toString());

    // when
    repository.lockPool(Asset.ETH);
    var afterTheLock = repository.findByExchangeId(SOME_EXCHANGE_ID);

    // then
    assertThat(afterTheLock).get().extracting(DepositAddress::address).isEqualTo(SOME_ETH_ADDRESS);
  }

  @Test
  void shouldReportASecondSlotForOneExchangeAsHeldMeanwhile() {
    // given
    repository.save(reservedSlot(Asset.ETH, SOME_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> repository.save(heldAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS, SOME_EXCHANGE_ID)))
      .isInstanceOf(ExchangeHoldsDepositAddressException.class)
      .hasCauseInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldLeaveADuplicateAddressAsAFailure() {
    // given
    repository.save(heldAddress(Asset.ETH, OTHER_ETH_ADDRESS, SOME_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> repository.save(heldAddress(Asset.USDT_ERC20, OTHER_ETH_ADDRESS, OTHER_EXCHANGE_ID)))
      .isInstanceOf(DataIntegrityViolationException.class);
  }
}
