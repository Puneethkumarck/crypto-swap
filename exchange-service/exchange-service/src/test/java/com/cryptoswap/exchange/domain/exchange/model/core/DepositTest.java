package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DepositTest {

  @Test
  void shouldTakeTheCountItsAssetNeedsWhenFirstSeen() {
    // given
    var expected = new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 1, 2);

    // when
    var actual = Deposit.firstSeen(seenDeposit(1), REQUIRED_CONFIRMATIONS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldKeepEverythingButTheConfirmationsWhenTheyRise() {
    // given
    var expected = new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 5, 12);

    // when
    var actual = new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 1, 12)
      .withConfirmations(5);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"11,false", "12,true", "13,true"})
  void shouldBeConfirmedFromTheRequiredCountOn(int confirmations, boolean confirmed) {
    // given
    var deposit = new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), confirmations,
      12);

    // when
    var actual = deposit.isConfirmed();

    // then
    assertThat(actual).isEqualTo(confirmed);
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // when / then
    assertThatThrownBy(
      () -> new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount(amount, Asset.BTC), 0, 2))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit has a positive amount, got %s BTC".formatted(amount));
  }

  @Test
  void shouldRefuseNegativeConfirmations() {
    // when / then
    assertThatThrownBy(
      () -> new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), -1, 2))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Confirmations are never negative, got -1");
  }

  @Test
  void shouldRefuseARequiredCountBelowOne() {
    // when / then
    assertThatThrownBy(
      () -> new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0, 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit needs at least one confirmation, got 0");
  }
}
