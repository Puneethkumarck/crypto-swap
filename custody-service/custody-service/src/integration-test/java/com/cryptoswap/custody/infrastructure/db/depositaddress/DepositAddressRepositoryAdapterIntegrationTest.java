package com.cryptoswap.custody.infrastructure.db.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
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
    assertThat(repository.countIssued(Asset.BTC)).isEqualTo(1);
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
  void shouldReportASecondAddressForOneExchangeAsHeldMeanwhile() {
    // given
    repository.save(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID));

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
