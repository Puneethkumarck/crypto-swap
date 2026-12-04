package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.SOME_DROPPED_AT;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositDroppedNotification;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

class DepositDroppedMapperTest {

  private final DepositDroppedMapper mapper = Mappers.getMapper(DepositDroppedMapper.class);

  @Test
  void shouldMapADropToTheExchangeAndTheTransfer() {
    // when
    var actual = mapper.toDomain(depositDroppedNotification(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).isEqualTo(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID));
  }

  @Test
  void shouldKeepADropWithNoExchangeId() {
    // when
    var actual = mapper.toDomain(depositDroppedNotification(null));

    // then
    assertThat(actual).isEqualTo(new DepositDropped(null, SOME_TRANSFER_ID));
  }

  // A drop with no Exchange names its deposit with no confirmations, so it can be kept before its notification (#44).
  @Test
  void shouldMapADropWithNoExchangeToTheUnassignedDepositItDrops() {
    // when
    var actual = mapper.toUnassigned(depositDroppedNotification(null));

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositDropped(SOME_DEPOSIT_ADDRESS, new SeenDeposit(SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, new CryptoAmount(new BigDecimal("0.5"), Asset.BTC), 0)));
  }

  @ParameterizedTest
  @CsvSource({"BTC,BTC", "ETH,ETH", "USDT_ERC20,USDT", "USDC_ERC20,USDC"})
  void shouldMapEachCustodyAssetToOurs(AssetCode code, Asset asset) {
    // when
    var actual = mapper.toAsset(code);

    // then
    assertThat(actual).isEqualTo(asset);
  }

  @Test
  void shouldRefuseAnUnassignedDropWithNoDepositAddress() {
    // given
    var notification = new DepositDroppedNotification(null, null, SOME_TRANSFER_ID, SOME_TRANSACTION_HASH,
      AssetCode.BTC, new BigDecimal("0.5"), SOME_DROPPED_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A deposit drop has no Deposit Address");
  }

  @Test
  void shouldRefuseAnUnassignedDropWithNoAsset() {
    // given
    var notification = new DepositDroppedNotification(null, SOME_DEPOSIT_ADDRESS, SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, null, new BigDecimal("0.5"), SOME_DROPPED_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A deposit drop has no asset");
  }

  @Test
  void shouldRefuseAnUnassignedDropWithNoAmount() {
    // given
    var notification = new DepositDroppedNotification(null, SOME_DEPOSIT_ADDRESS, SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, AssetCode.BTC, null, SOME_DROPPED_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A deposit drop has no amount");
  }
}
