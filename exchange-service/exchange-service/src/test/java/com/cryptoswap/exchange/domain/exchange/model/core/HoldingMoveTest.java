package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.COMPLETED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.FAILED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class HoldingMoveTest {

  private static final HoldingMove REQUESTED = HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT,
    SOME_REFUND_FEE_ESTIMATE);

  @Test
  void shouldRecordACompletedResultWithItsHashAndFee() {
    // when
    var actual = REQUESTED.settled(COMPLETED_HOLDING_MOVE);

    // then
    assertThat(actual).isEqualTo(new HoldingMove(SOME_HOLDING_MOVE_REFERENCE, 1, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, TransferState.COMPLETED, SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE));
  }

  @Test
  void shouldRecordAFailedResult() {
    // when
    var actual = REQUESTED.settled(FAILED_HOLDING_MOVE);

    // then
    assertThat(actual).isEqualTo(new HoldingMove(SOME_HOLDING_MOVE_REFERENCE, 1, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, TransferState.FAILED, null, null));
  }

  @Test
  void shouldRefuseAnAmountThatIsNotPositive() {
    // given
    var zero = new CryptoAmount(BigDecimal.ZERO, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, zero, SOME_REFUND_FEE_ESTIMATE))
      .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldRefuseAWithheldAmountInAnotherAsset() {
    // given
    var eth = new CryptoAmount(new BigDecimal("0.001"), Asset.ETH);

    // when / then
    assertThatThrownBy(() -> HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT, eth))
      .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldRefuseACompletedMoveWithNoHash() {
    // when / then
    assertThatThrownBy(() -> new HoldingMove(SOME_HOLDING_MOVE_REFERENCE, 1, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, TransferState.COMPLETED, null, null))
      .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldRefuseADelayThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> new HoldingMoveDelay(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldGiveOnlyARequestedMoveAWait() {
    // given
    var wait = new ResultWait(SOME_HOLDING_MOVE_REFERENCE, Duration.ofHours(2));

    // when / then
    assertThat(HoldingMoveStart.requested(wait).resultWait()).isEqualTo(wait);
    assertThatThrownBy(() -> new HoldingMoveStart(HoldingMoveStart.Kind.ADDRESS_ON_FILE, wait))
      .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldRefuseAnAttemptBelowOne() {
    // when / then
    assertThatThrownBy(() -> HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, 0, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A move's attempt is 1 or more, got 0");
  }
}
