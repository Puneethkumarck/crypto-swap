package com.cryptoswap.ledger.domain.posting.model.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.ledger.domain.common.model.Asset;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AccountBalanceTest {

  @ParameterizedTest
  @CsvSource({
    "CUSTODY, BTC, 0.5, 0.50000000",
    "VENUE, ETH, 10, 10.000000000000000000",
    "HOLDING_WALLET, USDT, 0.25, 0.250000",
    "NETWORK_FEES, ETH, 0.001, 0.001000000000000000",
    "VENUE_FEES, USDC, 1.5, 1.500000",
    "MARGIN, BTC, -0.01, 0.01000000",
    "OWED_TO_GUESTS, BTC, -0.5, 0.50000000",
    "CUSTODY, BTC, -0.1, -0.10000000",
    "OWED_TO_GUESTS, USDT, 3, -3.000000"})
  void shouldReportABalanceOnTheAccountsNormalSideWithTheAssetsDecimals(Account account, Asset asset,
    BigDecimal debitMinusCredit, String expected) {
    // when
    var actual = AccountBalance.of(account, asset, debitMinusCredit);

    // then
    assertThat(actual.balance().value().toPlainString()).isEqualTo(expected);
    assertThat(actual.asset()).isEqualTo(asset);
    assertThat(actual.account()).isEqualTo(account);
  }

  @Test
  void shouldReadADatabaseSumWithEighteenDecimalPlaces() {
    // when
    var actual = AccountBalance.of(Account.CUSTODY, Asset.BTC, new BigDecimal("0.500000000000000000"));

    // then
    assertThat(actual.balance().value().toPlainString()).isEqualTo("0.50000000");
  }
}
