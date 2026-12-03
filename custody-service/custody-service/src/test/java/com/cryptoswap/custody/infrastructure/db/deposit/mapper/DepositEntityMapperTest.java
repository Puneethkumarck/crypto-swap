package com.cryptoswap.custody.infrastructure.db.deposit.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedDeposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

class DepositEntityMapperTest {

  private final DepositEntityMapper mapper = Mappers.getMapper(DepositEntityMapper.class);

  @Test
  void shouldStoreTheAmountAsItsValueAndAsset() {
    // given
    var deposit = seenDeposit(SOME_ETH_ADDRESS, CryptoAmount.of("12.5", Asset.USDT_ERC20), SOME_EXCHANGE_ID, 2);

    // when
    var entity = mapper.toEntity(deposit);

    // then
    assertThat(entity.getAmount()).isEqualTo(new BigDecimal("12.5"));
    assertThat(entity.getAsset()).isEqualTo(Asset.USDT_ERC20);
    assertThat(entity).usingRecursiveComparison().ignoringFields("amount", "asset", "status", "statusHistory")
      .isEqualTo(deposit);
  }

  @Test
  void shouldReadBackWhatItWrote() {
    // given
    var deposit = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0);

    // when
    var actual = mapper.toDomain(mapper.toEntity(deposit));

    // then
    assertThat(actual).isEqualTo(deposit);
  }

  @Test
  void shouldStoreTheCurrentStatusAndTheHistoryOfADroppedDeposit() {
    // given
    var deposit = droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID);

    // when
    var entity = mapper.toEntity(deposit);

    // then
    assertThat(entity.getStatus()).isEqualTo(Deposit.Status.DROPPED);
    assertThat(mapper.toDomain(entity)).isEqualTo(deposit);
  }

  @ParameterizedTest
  @CsvSource({"0.500000000000000000, 0.5", "1000.000000000000000000, 1000",
    "0.000000000000000001, 0.000000000000000001"})
  void shouldReadAStoredValueWithoutTheColumnsTrailingZeros(String stored, String expected) {
    // given
    var entity = mapper.toEntity(seenDeposit(SOME_ETH_ADDRESS, eth("1"), null, 0));
    entity.setAmount(new BigDecimal(stored));

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual.amount()).isEqualTo(eth(expected));
  }
}
