package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SweepTransferTest {

  @Test
  void shouldBeRequestedWithNothingReported() {
    // when
    var actual = SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);

    // then
    assertThat(actual).isEqualTo(new SweepTransfer(SOME_SWEEP_REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS,
      TransferState.REQUESTED, null, null));
  }

  @Test
  void shouldKeepWhatCustodyServiceReportedForACompletedSweep() {
    // given
    var requested = SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);

    // when
    var actual = requested.settled(COMPLETED_SWEEP);

    // then
    assertThat(actual).isEqualTo(new SweepTransfer(SOME_SWEEP_REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS,
      TransferState.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE));
  }

  @Test
  void shouldKeepTheHashOfASendThatFailedOnChain() {
    // given
    var requested = SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);
    var failed = new TransferResult(TransferOutcome.FAILED, SOME_SWEEP_HASH, SOME_SWEEP_FEE);

    // when
    var actual = requested.settled(failed);

    // then
    assertThat(actual).isEqualTo(new SweepTransfer(SOME_SWEEP_REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS,
      TransferState.FAILED, SOME_SWEEP_HASH, SOME_SWEEP_FEE));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // given
    var notPositive = new CryptoAmount(new BigDecimal(amount), Asset.BTC);

    // when / then
    assertThatThrownBy(() -> SweepTransfer.requested(SOME_SWEEP_REFERENCE, notPositive, SOME_FUNDING_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A sweep has a positive amount, got " + notPositive);
  }

  @Test
  void shouldRefuseACompletedSweepWithoutAHash() {
    // when / then
    assertThatThrownBy(() -> new SweepTransfer(SOME_SWEEP_REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS,
      TransferState.COMPLETED, null, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed sweep has a transaction hash");
  }

  @Test
  void shouldRefuseAnAttemptBelowOne() {
    // when / then
    assertThatThrownBy(() -> SweepTransfer.requested(SOME_SWEEP_REFERENCE, 0, SOME_SWEPT_AMOUNT,
      SOME_FUNDING_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A sweep's attempt is 1 or more, got 0");
  }

  @Test
  void shouldKeepItsAttemptWhenSettled() {
    // given
    var second = SweepTransfer.requested(SOME_SWEEP_REFERENCE + ":2", 2, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);

    // when
    var actual = second.settled(COMPLETED_SWEEP);

    // then
    assertThat(actual).isEqualTo(new SweepTransfer(SOME_SWEEP_REFERENCE + ":2", 2, SOME_SWEPT_AMOUNT,
      SOME_FUNDING_ADDRESS, TransferState.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE));
  }
}
