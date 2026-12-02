package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DepositSignalTest {

  @ParameterizedTest
  @CsvSource({"1,true", "2,true", "3,false"})
  void shouldBeNoNewerThanAnEarlierReportOfTheSameTransferWithAsManyConfirmations(int confirmations,
    boolean noNewer) {
    // given
    var earlier = signal(SOME_TRANSFER_ID, 2);

    // when
    var actual = signal(SOME_TRANSFER_ID, confirmations).isNoNewerThan(earlier);

    // then
    assertThat(actual).isEqualTo(noNewer);
  }

  @Test
  void shouldBeNewerWhenItReportsAnotherTransfer() {
    // given
    var earlier = signal(SOME_TRANSFER_ID, 2);

    // when
    var actual = signal(OTHER_TRANSFER_ID, 0).isNoNewerThan(earlier);

    // then
    assertThat(actual).isFalse();
  }

  private static DepositSignal signal(String transferId, int confirmations) {
    return new DepositSignal(transferId, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, confirmations);
  }
}
