package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.FAILED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import java.util.Objects;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

// The fixtures' screened Exchange received 0.5 BTC; the fee estimate is 0.0001 BTC.
class ExchangeRefundTest {

  @Nested
  class WhenRequested {

    @Test
    void shouldMoveToFailedThenRecordTheRefundLessTheFeeAndRequestIt() {
      // when
      var actual = refundEntered(screenedExchange());

      // then
      assertThat(actual).extracting(change -> change.exchange().getCurrentState(), change -> change.event())
        .containsExactly(
          org.assertj.core.groups.Tuple.tuple(Exchange.Stage.REFUND_TRIGGERED,
            new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED, SOME_REFUND_TIME)),
          org.assertj.core.groups.Tuple.tuple(Exchange.Stage.REFUND_TRIGGERED,
            new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
              SOME_REFUND_ADDRESS)));
      var refunding = actual.getLast().exchange();
      assertThat(refunding.refundReason()).isEqualTo(SOME_REFUND_REASON);
      assertThat(refunding.refund()).isEqualTo(RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
        SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldSendATokenDepositWholeWithNoFeeEstimate() {
      // given
      var usdt = tokenExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(usdt, usdt.refundSteps(SOME_REFUND_REASON, null,
        SOME_REFUND_CLOCK)).getLast().exchange();

      // then
      assertThat(Objects.requireNonNull(actual.refund()).amount()).isEqualTo(cryptoAmount("50", Asset.USDT));
      assertThat(actual.refund().withheld()).isEqualTo(cryptoAmount("0", Asset.USDT));
    }

    @ParameterizedTest
    @CsvSource({"0.6, false", "0.5, false", "0.49999999, true"})
    void shouldRefundOnlyADepositLargerThanTheFee(String fee, boolean expected) {
      // when
      var actual = screenedExchange().canRefund(cryptoAmount(fee, Asset.BTC));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldRefuseToRecordTheRefundTwice() {
      // when / then
      assertThatThrownBy(() -> refundingExchange().recordRefund(SOME_REFUND_FEE_ESTIMATE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s is not waiting for its refund to be recorded".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldStopWithNoTransferWhenNothingCanBeRefunded() {
      // when
      var actual = screenedExchange().stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_UNAVAILABLE);
      assertThat(actual.exchange().refund()).isNull();
      assertThat(actual.exchange().refundReason()).isEqualTo(SOME_REFUND_REASON);
      assertThat(actual.event()).isEqualTo(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
        SOME_REFUND_TIME));
    }

    @Test
    void shouldStopWithNoTransferWhenNoRefundAddressIsOnFile() {
      // when
      var actual = screenedExchange().stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_ADDRESS_MISSING);
      assertThat(actual.exchange().refund()).isNull();
      assertThat(actual.exchange().isDelayed()).isTrue();
    }

    @Test
    void shouldStopInTheRefundsFailedStageWhenTheRefundCannotBeRequested() {
      // when
      var actual = screenedExchange().failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
      assertThat(actual.exchange().refund()).isNull();
      assertThat(actual.exchange().status()).isEqualTo(Exchange.Status.FAILED);
    }
  }

  @Nested
  class WhenSettled {

    @Test
    void shouldMoveToRefundedWithTheHashAndFeeWhenConfirmed() {
      // when
      var actual = refunded(refundingExchange(), COMPLETED_REFUND);

      // then
      var settled = actual.getLast().exchange();
      assertThat(settled.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_COMPLETED);
      assertThat(actual.getLast().event()).isEqualTo(new ExchangeStatusChanged(SOME_EXCHANGE_ID,
        Exchange.Status.REFUNDED, SOME_REFUND_TIME));
      assertThat(Objects.requireNonNull(settled.refund()).transactionHash()).isEqualTo(SOME_REFUND_HASH);
      assertThat(settled.refund().networkFee()).isEqualTo(SOME_REFUND_NETWORK_FEE);
    }

    @Test
    void shouldFailTheStepWhenTheRefundFailed() {
      // when
      var actual = refunded(refundingExchange(), FAILED_REFUND).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
      assertThat(Objects.requireNonNull(actual.refund()).state()).isEqualTo(TransferState.FAILED);
    }

    @Test
    void shouldApplyAConfirmationThatArrivesAfterTheTimeout() {
      // when
      var actual = refunded(refundTimedOutExchange(), COMPLETED_REFUND).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_COMPLETED);
    }

    @Test
    void shouldOnlyRecordAFailureThatArrivesAfterTheTimeout() {
      // when
      var actual = refunded(refundTimedOutExchange(), FAILED_REFUND);

      // then
      assertThat(actual.getLast().exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
      assertThat(actual.getLast().event()).isNull();
    }

    @Test
    void shouldTakeNoStepOnceTheRefundWasReported() {
      // when
      var actual = refundedExchange().refundResultSteps(COMPLETED_REFUND, SOME_REFUND_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class WhenPosting {

    @Test
    void shouldCompleteThePostingWithinRefundedWhenPosted() {
      // when
      var actual = new ExchangeStateUpdater().apply(refundPostingExchange(), refundPostingExchange()
        .refundPostingSteps(PostingOutcome.POSTED, SOME_REFUND_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_POSTING_COMPLETED);
      assertThat(actual.status()).isEqualTo(Exchange.Status.REFUNDED);
    }

    @Test
    void shouldFailThePostingWithinRefundedWhenRefusedAndNotDelay() {
      // when
      var actual = new ExchangeStateUpdater().apply(refundPostingExchange(), refundPostingExchange()
        .refundPostingSteps(PostingOutcome.REFUSED, SOME_REFUND_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_POSTING_FAILED);
      assertThat(actual.status()).isEqualTo(Exchange.Status.REFUNDED);
      assertThat(actual.isDelayed()).isFalse();
    }
  }

  // A clear 50 USDT deposit for ETH, screened, as the fixtures' BTC Exchange is.
  private static Exchange tokenExchange() {
    var screened = screenedExchange();
    var deposit = Objects.requireNonNull(screened.deposit());
    return screened.toBuilder()
      .pair(new Pair(Asset.USDT, Asset.ETH))
      .sendAmount(cryptoAmount("50", Asset.USDT))
      .deposit(new Deposit(deposit.transferId(), deposit.transactionHash(), cryptoAmount("50", Asset.USDT),
        deposit.confirmations(), deposit.requiredConfirmations()))
      .build();
  }
}
