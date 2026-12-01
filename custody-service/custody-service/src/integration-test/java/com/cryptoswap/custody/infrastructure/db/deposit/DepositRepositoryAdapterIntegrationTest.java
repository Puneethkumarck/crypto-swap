package com.cryptoswap.custody.infrastructure.db.deposit;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

// Each test rolls back.
@Transactional
class DepositRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final DepositRepository deposits;
  private final DepositAddressRepository depositAddresses;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  DepositRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, DepositRepository deposits,
    DepositAddressRepository depositAddresses, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.deposits = deposits;
    this.depositAddresses = depositAddresses;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM deposit");
    jdbcTemplate.update("DELETE FROM deposit_address");
  }

  @Test
  void shouldReadBackWhatItSavedByTransferAndAddress() {
    // given
    var saved = deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.123456789012345678"), SOME_EXCHANGE_ID, 0));

    // when
    var actual = deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).contains(saved);
    assertThat(saved.version()).isZero();
  }

  @Test
  void shouldKeepADepositWithoutAnExchange() {
    // given
    var saved = deposits.save(seenDeposit(SOME_ETH_ADDRESS, CryptoAmount.of("250", Asset.USDT_ERC20), null, 0));

    // when
    var actual = deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).contains(saved);
  }

  @Test
  void shouldSaveTheConfirmationsADepositGained() {
    // given
    var seen = deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0));
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var further = seen.confirmedFurther(deposit(4, credit), credit, CONFIRM_CLOCK).orElseThrow();

    // when
    var saved = deposits.save(further);

    // then
    var expected = new Deposit(further.id(), further.transferId(), further.address(), further.exchangeId(),
      further.amount(), further.transactionHash(), 4, further.firstSeenAt(), further.updatedAt(), 1L);
    assertThat(saved).isEqualTo(expected);
    assertThat(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).contains(expected);
  }

  @Test
  void shouldFindNothingForAnotherTransferOrAddress() {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0));

    // when / then
    assertThat(deposits.findByTransferIdAndAddress(OTHER_TRANSFER_ID, SOME_ETH_ADDRESS)).isEmpty();
    assertThat(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, OTHER_ETH_ADDRESS)).isEmpty();
  }

  @Test
  void shouldRefuseASecondDepositForTheSameTransferAndAddress() {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0));

    // when / then
    assertThatThrownBy(() -> deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 1)))
      .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldFindADepositAddressInAnotherLetterCase() {
    // given
    var held = depositAddresses.save(heldAddress(Asset.USDT_ERC20, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID));

    // when
    var lower = depositAddresses.findByAddress(SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT));
    var exact = depositAddresses.findByAddress(SOME_ETH_ADDRESS);

    // then
    assertThat(lower).contains(held);
    assertThat(exact).contains(held);
    assertThat(depositAddresses.findByAddress(OTHER_ETH_ADDRESS)).isEmpty();
  }
}
