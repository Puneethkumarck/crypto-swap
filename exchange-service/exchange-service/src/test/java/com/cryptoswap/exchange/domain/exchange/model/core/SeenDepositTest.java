package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SeenDepositTest {

  @Test
  void shouldKeepADepositWithNoConfirmations() {
    // when
    var actual = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0);

    // then
    assertThat(actual.confirmations()).isZero();
  }

  @Test
  void shouldRefuseNegativeConfirmations() {
    // when / then
    assertThatThrownBy(
      () -> new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), -1))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Confirmations are never negative, got -1");
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // when / then
    assertThatThrownBy(
      () -> new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount(amount, Asset.BTC), 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit has a positive amount, got %s BTC".formatted(amount));
  }

  @Test
  void shouldRefuseABlankTransferId() {
    // when / then
    assertThatThrownBy(() -> new SeenDeposit(" ", SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit has a transfer ID");
  }

  @Test
  void shouldRefuseABlankTransactionHash() {
    // when / then
    assertThatThrownBy(() -> new SeenDeposit(SOME_TRANSFER_ID, "", cryptoAmount("0.5", Asset.BTC), 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit has a transaction hash");
  }

  @Test
  void shouldRefuseAMissingTransactionHash() {
    // when / then
    assertThatThrownBy(() -> new SeenDeposit(SOME_TRANSFER_ID, null, cryptoAmount("0.5", Asset.BTC), 0))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("transactionHash");
  }
}
