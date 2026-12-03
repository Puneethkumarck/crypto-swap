package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.SOME_FIRST_SEEN_AT;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositNotified;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

class DepositNotificationMapperTest {

  private final DepositNotificationMapper mapper = Mappers.getMapper(DepositNotificationMapper.class);

  @Test
  void shouldMapANotificationToTheDepositItReports() {
    // when
    var actual = mapper.toDomain(depositNotification(SOME_EXCHANGE_ID, 1));

    // then
    assertThat(actual).isEqualTo(new DepositNotified(SOME_EXCHANGE_ID, seenDeposit(1)));
  }

  @Test
  void shouldKeepANotificationWithNoExchangeId() {
    // when
    var actual = mapper.toDomain(depositNotification(null, 0));

    // then
    assertThat(actual).isEqualTo(new DepositNotified(null, seenDeposit(0)));
  }

  // A deposit to an address no Exchange holds is named by that address (#44).
  @Test
  void shouldMapANotificationWithNoExchangeToAnUnassignedDeposit() {
    // when
    var actual = mapper.toUnassigned(depositNotification(null, 1));

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositNotified(SOME_DEPOSIT_ADDRESS, seenDeposit(1)));
  }

  @Test
  void shouldRefuseAnUnassignedNotificationWithNoDepositAddress() {
    // given
    var notification = new DepositNotification(null, null, SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, 0,
      AssetCode.BTC, new BigDecimal("0.5"), SOME_FIRST_SEEN_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A deposit notification has no Deposit Address");
  }

  @ParameterizedTest
  @CsvSource({"BTC,BTC", "ETH,ETH", "USDT_ERC20,USDT", "USDC_ERC20,USDC"})
  void shouldMapEachCustodyAssetToOurs(AssetCode code, Asset asset) {
    // when
    var actual = mapper.toDomain(code);

    // then
    assertThat(actual).isEqualTo(asset);
  }

  @Test
  void shouldRefuseANotificationWithNoTransactionHash() {
    // given
    var notification = new DepositNotification(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSFER_ID, null, 0,
      AssetCode.BTC, new BigDecimal("0.5"), SOME_FIRST_SEEN_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("transactionHash");
  }

  @Test
  void shouldRefuseANotificationWithNoAsset() {
    // given
    var notification = new DepositNotification(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, 0, null, new BigDecimal("0.5"), SOME_FIRST_SEEN_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(notification))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A deposit notification has no asset");
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalsThanItsAsset() {
    // given
    var notification = new DepositNotification(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, 0, AssetCode.BTC, new BigDecimal("0.123456789"), SOME_FIRST_SEEN_AT);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(notification))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("BTC has 8 decimals, got 0.123456789");
  }
}
