package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PayoutTransferTest {

  private static final PayoutTransfer REQUESTED = PayoutTransfer.requested(SOME_PAYOUT_REFERENCE,
    SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS);

  @Test
  void shouldStartRequestedWithNothingReported() {
    // when
    var actual = PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(new PayoutTransfer(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      SOME_RECIPIENT_ADDRESS, TransferState.REQUESTED, null, null, null, null, null));
  }

  // The Venue takes its fee out of the amount withdrawn: the Guest receives the rest.
  @Test
  void shouldPayOutTheAmountLessTheFeeWhenCompleted() {
    // when
    var actual = REQUESTED.settled(COMPLETED_PAYOUT);

    // then
    assertThat(actual).isEqualTo(new PayoutTransfer(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      SOME_RECIPIENT_ADDRESS, TransferState.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE,
      SOME_PAID_OUT, null));
  }

  @Test
  void shouldKeepTheReasonWhenFailed() {
    // when
    var actual = REQUESTED.settled(FAILED_PAYOUT);

    // then
    assertThat(actual).isEqualTo(new PayoutTransfer(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      SOME_RECIPIENT_ADDRESS, TransferState.FAILED, null, null, null, null, SOME_PAYOUT_FAILURE));
  }

  @Test
  void shouldRefuseAnAmountThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, eth("0"), SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A payout has a positive amount, got 0 ETH");
  }

  @Test
  void shouldRefuseACompletedPayoutWithoutItsHash() {
    // when / then
    assertThatThrownBy(() -> new PayoutTransfer(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS,
      TransferState.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, null, SOME_PAYOUT_FEE, SOME_PAID_OUT, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed payout has its hash, network fee and amount paid out");
  }

  @Test
  void shouldRefuseAnAmountPaidOutInAnotherAsset() {
    // when / then
    assertThatThrownBy(() -> new PayoutTransfer(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS,
      TransferState.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE, btc("1"), null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A payout pays out a positive amount of ETH, got 1 BTC");
  }
}
