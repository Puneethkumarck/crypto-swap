package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DepositSignalTest {

  @ParameterizedTest
  @CsvSource({"1,true", "2,true", "3,false"})
  void shouldBeNoNewerThanAnEarlierReportOfTheSameTransferWithAsManyConfirmations(int confirmations,
    boolean noNewer) {
    // given
    var earlier = depositSignal(SOME_TRANSFER_ID, 2);

    // when
    var actual = depositSignal(SOME_TRANSFER_ID, confirmations).isNoNewerThan(earlier);

    // then
    assertThat(actual).isEqualTo(noNewer);
  }

  @Test
  void shouldBeNewerWhenItReportsAnotherTransfer() {
    // given
    var earlier = depositSignal(SOME_TRANSFER_ID, 2);

    // when
    var actual = depositSignal(OTHER_TRANSFER_ID, 0).isNoNewerThan(earlier);

    // then
    assertThat(actual).isFalse();
  }
}
