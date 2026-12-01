package com.cryptoswap.ledger.domain.posting.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class EntryTest {

  @ParameterizedTest
  @CsvSource({"DEBIT, 0.5", "CREDIT, -0.5"})
  void shouldCountADebitUpAndACreditDown(Side side, BigDecimal expected) {
    // given
    var entry = new Entry(Account.CUSTODY, side, new CryptoAmount(new BigDecimal("0.5"), Asset.BTC));

    // when
    var actual = entry.debitMinusCredit();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new CryptoAmount(expected, Asset.BTC));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // given
    var value = new CryptoAmount(new BigDecimal(amount), Asset.BTC);

    // when / then
    assertThatThrownBy(() -> new Entry(Account.CUSTODY, Side.DEBIT, value))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An entry's amount must be positive, got " + amount);
  }
}
