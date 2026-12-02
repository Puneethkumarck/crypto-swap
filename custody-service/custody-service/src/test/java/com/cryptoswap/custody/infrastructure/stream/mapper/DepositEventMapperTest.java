package com.cryptoswap.custody.infrastructure.stream.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_DEPOSIT_PUBLIC_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DepositEventMapperTest {

  private final DepositEventMapper mapper = new DepositEventMapperImpl();

  @Test
  void shouldCarryTheDepositIntoTheContract() {
    // given
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 2,
      CryptoAmount.of("12.5", Asset.USDC_ERC20), FIRST_SEEN_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    var expected = new DepositNotification(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 2,
      AssetCode.USDC_ERC20, new BigDecimal("12.5"), FIRST_SEEN_AT);
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldLeaveTheExchangeOutWhenNoExchangeHeldTheAddress() {
    // given
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
      CryptoAmount.of("1", Asset.ETH), FIRST_SEEN_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    assertThat(actual.exchangeId()).isNull();
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldNameEveryAssetInTheContract(Asset asset) {
    // given
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
      CryptoAmount.of("1", asset), FIRST_SEEN_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    assertThat(actual.asset().name()).isEqualTo(asset.name());
  }

  @Test
  void shouldCarryADroppedDepositIntoItsContract() {
    // given
    var event = new DepositDropped(SOME_DEPOSIT_PUBLIC_ID, SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, CryptoAmount.of("12.5", Asset.USDC_ERC20), FIRST_SEEN_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    var expected = new DepositDroppedNotification(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH,
      AssetCode.USDC_ERC20, new BigDecimal("12.5"), FIRST_SEEN_AT);
    assertThat(actual).isEqualTo(expected);
  }
}
