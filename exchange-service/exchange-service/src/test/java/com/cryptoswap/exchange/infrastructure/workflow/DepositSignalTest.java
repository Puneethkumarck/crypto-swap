package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DepositSignalTest {

  @Test
  void shouldCarryTheDepositAsPlainValues() {
    // given
    var expected = new DepositSignal(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 1);

    // when
    var actual = DepositSignal.of(seenDeposit(1));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldGiveBackTheDepositItCarries() {
    // when
    var actual = DepositSignal.of(seenDeposit(3)).toSeenDeposit();

    // then
    assertThat(actual).isEqualTo(seenDeposit(3));
  }

  @ParameterizedTest
  @CsvSource({"1,true", "2,true", "3,false"})
  void shouldBeNoNewerThanAnEarlierReportOfTheSameTransferWithAsManyConfirmations(int confirmations,
    boolean noNewer) {
    // given
    var earlier = DepositSignal.of(seenDeposit(2));

    // when
    var actual = DepositSignal.of(seenDeposit(confirmations)).isNoNewerThan(earlier);

    // then
    assertThat(actual).isEqualTo(noNewer);
  }

  @Test
  void shouldBeNewerWhenItReportsAnotherTransfer() {
    // given
    var earlier = DepositSignal.of(seenDeposit(2));
    var other = new DepositSignal(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 0);

    // when
    var actual = other.isNoNewerThan(earlier);

    // then
    assertThat(actual).isFalse();
  }
}
