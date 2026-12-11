package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.FAILED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURNED;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FEE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VenueReturnTransferTest {

  private static final String REFERENCE = "5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90:VENUE_RETURN_TRIGGERED";
  private static final VenueReturnTransfer REQUESTED = VenueReturnTransfer.requested(REFERENCE, 1, SOME_SWEPT_AMOUNT,
    SOME_REFUND_ADDRESS);

  @Test
  void shouldStartRequestedWithNothingReported() {
    // when
    var actual = VenueReturnTransfer.requested(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS);

    // then
    assertThat(actual).isEqualTo(new VenueReturnTransfer(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS,
      TransferState.REQUESTED, null, null, null, null, null));
  }

  @Test
  void shouldReturnTheAmountLessTheFeeWhenCompleted() {
    // when
    var actual = REQUESTED.settled(COMPLETED_RETURN);

    // then
    assertThat(actual).isEqualTo(new VenueReturnTransfer(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS,
      TransferState.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, SOME_RETURN_HASH, SOME_RETURN_FEE, SOME_RETURNED, null));
  }

  @Test
  void shouldKeepTheReasonWhenFailed() {
    // when
    var actual = REQUESTED.settled(FAILED_RETURN);

    // then
    assertThat(actual).isEqualTo(new VenueReturnTransfer(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS,
      TransferState.FAILED, null, null, null, null, SOME_RETURN_FAILURE));
  }

  @Test
  void shouldRefuseAnAttemptBelowOne() {
    // when / then
    assertThatThrownBy(() -> VenueReturnTransfer.requested(REFERENCE, 0, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A return's attempt is 1 or more, got 0");
  }

  @Test
  void shouldRefuseANothingToReturn() {
    // when / then
    assertThatThrownBy(() -> VenueReturnTransfer.requested(REFERENCE, 1, btc("0"), SOME_REFUND_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessageStartingWith("A return has a positive amount");
  }

  @Test
  void shouldRefuseACompletedReturnWithoutItsHash() {
    // when / then
    assertThatThrownBy(() -> new VenueReturnTransfer(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS,
      TransferState.COMPLETED, null, null, SOME_RETURN_FEE, SOME_RETURNED, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed return has its hash, network fee and amount received");
  }

  @Test
  void shouldRefuseAnAmountReceivedInAnotherAsset() {
    // when / then
    assertThatThrownBy(() -> new VenueReturnTransfer(REFERENCE, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS,
      TransferState.COMPLETED, null, SOME_RETURN_HASH, SOME_RETURN_FEE, eth("0.4"), null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessageStartingWith("A return pays a positive amount of BTC");
  }
}
