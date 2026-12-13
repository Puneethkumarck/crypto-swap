package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.convertedReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.nothingPaidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.nothingToSellBackExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.payoutRefusedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellingBackExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallPendingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_TIME;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.PART_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.nothingSoldAtTheCapExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedAtTheCapExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedWithNothingToSellBackExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.FAILED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_HELD_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_KEY;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_REASON;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURNED;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FEE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_LEFTOVER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.orderFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.orderFailedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retried;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returningExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.sweepPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.UNFILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RecoveryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RecoveryOrdered;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ExchangeRecoveryTest {

  private static final CryptoAmount BTC_HALF = new CryptoAmount(new BigDecimal("0.5"), Asset.BTC);

  @Nested
  class WhenOrderingARecovery {

    static Stream<Arguments> retryStops() {
      return Stream.of(
        Arguments.of("the Venue credit timed out", (Supplier<Exchange>) () -> creditFailedExchange()),
        Arguments.of("the sweep Posting timed out", (Supplier<Exchange>) () -> sweepPostingFailedExchange()),
        Arguments.of("a Venue Order failed", (Supplier<Exchange>) () -> orderFailedExchange()),
        Arguments.of("a Venue Order Posting timed out",
          (Supplier<Exchange>) () -> firstOrderPostingFailedExchange()),
        Arguments.of("the payout failed", (Supplier<Exchange>) () -> payoutRefusedExchange()),
        Arguments.of("the return timed out", (Supplier<Exchange>) () -> returnTimedOutExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("retryStops")
    void shouldRecordTheRetryAndSignalTheWorkflow(String name, Supplier<Exchange> exchange) {
      // given
      var stopped = exchange.get();
      var recoveries = new ArrayList<>(stopped.recoveries());
      recoveries.add(OperatorRecovery.ordered(SOME_RETRY_ORDER, stopped.getCurrentState(), SOME_SWEEP_TIME));
      var expected = new ExchangeChangeResult(stopped.toBuilder().recoveries(recoveries).build(),
        new RecoveryOrdered(SOME_EXCHANGE_ID));

      // when
      var actual = stopped.orderRecovery(SOME_RETRY_ORDER, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    static Stream<Arguments> stopsBeforeTheSweep() {
      return Stream.of(
        Arguments.of("the deposit Posting was refused", (Supplier<Exchange>) () -> postingRefusedExchange()),
        Arguments.of("the deposit Posting timed out", (Supplier<Exchange>) () -> postingFailedExchange()),
        Arguments.of("the screening timed out", (Supplier<Exchange>) () -> screeningFailedExchange()),
        Arguments.of("the sweep failed", (Supplier<Exchange>) () -> sweepRefusedExchange()),
        Arguments.of("the sweep timed out", (Supplier<Exchange>) () -> sweepTimedOutExchange()),
        Arguments.of("the sweep was not requested", (Supplier<Exchange>) () -> sweepUnrequestedExchange()),
        Arguments.of("the move failed", (Supplier<Exchange>) () -> holdingMoveRefusedExchange()),
        Arguments.of("the move timed out", (Supplier<Exchange>) () -> holdingMoveTimedOutExchange()),
        Arguments.of("the move was not requested", (Supplier<Exchange>) () -> holdingMoveUnrequestedExchange()),
        Arguments.of("the refund failed", (Supplier<Exchange>) () -> refundRefusedExchange()),
        Arguments.of("the refund timed out", (Supplier<Exchange>) () -> refundTimedOutExchange()),
        Arguments.of("the refund was not requested", (Supplier<Exchange>) () -> refundUnrequestedExchange()),
        Arguments.of("the refund Posting was refused", (Supplier<Exchange>) () -> refundPostingRefusedExchange()),
        Arguments.of("the refund Posting timed out", (Supplier<Exchange>) () -> refundPostingFailedExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stopsBeforeTheSweep")
    void shouldOfferARetryOfAStopBeforeTheSweep(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().retryOffered();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNameTheStopItWaitsIn() {
      // when
      var actual = refundUnrequestedExchange().retryStop();

      // then
      assertThat(actual).contains(Exchange.Stage.REFUND_FAILED);
    }

    @Test
    void shouldNameNoStopWhileRunning() {
      // when
      var actual = sweepingExchange().retryStop();

      // then
      assertThat(actual).isEmpty();
    }

    static Stream<Arguments> refundStops() {
      return Stream.of(
        Arguments.of("the sweep failed", (Supplier<Exchange>) () -> sweepRefusedExchange()),
        Arguments.of("the sweep was not requested", (Supplier<Exchange>) () -> sweepUnrequestedExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refundStops")
    void shouldRecordTheRefundOrderWhenTheCoinsAreStillAtTheDepositAddress(String name,
      Supplier<Exchange> exchange) {
      // given
      var stopped = exchange.get();
      var recoveries = new ArrayList<>(stopped.recoveries());
      recoveries.add(OperatorRecovery.ordered(SOME_REFUND_ORDER, Exchange.Stage.SWEEP_FAILED, SOME_SWEEP_TIME));
      var expected = new ExchangeChangeResult(stopped.toBuilder().recoveries(recoveries).build(),
        new RecoveryOrdered(SOME_EXCHANGE_ID));

      // when
      var actual = stopped.orderRecovery(SOME_REFUND_ORDER, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    static Stream<Arguments> noRefund() {
      return Stream.of(
        Arguments.of("the sweep timed out", (Supplier<Exchange>) () -> sweepTimedOutExchange()),
        Arguments.of("the deposit Posting was refused", (Supplier<Exchange>) () -> postingRefusedExchange()),
        Arguments.of("the screening timed out", (Supplier<Exchange>) () -> screeningFailedExchange()),
        Arguments.of("the move failed", (Supplier<Exchange>) () -> holdingMoveRefusedExchange()),
        Arguments.of("the sweep Posting timed out", (Supplier<Exchange>) () -> sweepPostingFailedExchange()),
        Arguments.of("a refund is ordered", (Supplier<Exchange>) () -> ordered(sweepRefusedExchange(),
          SOME_REFUND_ORDER)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("noRefund")
    void shouldRefuseTheRefundUnlessTheSweepFailedOrNeverLeft(String name, Supplier<Exchange> exchange) {
      // given
      var stopped = exchange.get();

      // when / then
      assertThatThrownBy(() -> stopped.orderRecovery(new RecoveryOrder("recovery-2", RecoveryAction.REFUND,
        SOME_RECOVERY_REASON), SOME_SWEEP_CLOCK))
        .isInstanceOf(RecoveryNotOfferedException.class)
        .hasMessage("Exchange %s is offered no REFUND in %s".formatted(SOME_EXCHANGE_ID, stopped.getCurrentState()));
    }

    @Test
    void shouldRefuseAReturnWhenTheSweepFailed() {
      // given
      var failed = sweepRefusedExchange();

      // when / then
      assertThatThrownBy(() -> failed.orderRecovery(SOME_RETURN_ORDER, SOME_SWEEP_CLOCK))
        .isInstanceOf(RecoveryNotOfferedException.class);
    }

    @Test
    void shouldAwaitTheRefundOnceOrdered() {
      // when
      var actual = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER).awaitsRefundOrder();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldRefuseASecondOrderWhileOneIsOpen() {
      // given
      var ordered = ordered(sweepPostingFailedExchange(), SOME_RETRY_ORDER);

      // when / then
      assertThatThrownBy(() -> ordered.orderRecovery(new RecoveryOrder("recovery-2", RecoveryAction.RETRY,
        SOME_RECOVERY_REASON), SOME_SWEEP_CLOCK))
        .isInstanceOf(RecoveryNotOfferedException.class);
    }

    @Test
    void shouldLapseAnOrderWhenALateResultMovesTheExchangeOn() {
      // given
      var ordered = ordered(sweepPostingFailedExchange(), SOME_RETRY_ORDER);
      var posted = new ExchangeStateUpdater().apply(ordered, ordered.sweepPostingSteps(PostingOutcome.POSTED,
        SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = posted.openRecovery();

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldNotOpenALapsedOrderAgainWhenTheSameStopComesBack() {
      // given
      var later = Clock.offset(SOME_SWEEP_CLOCK, Duration.ofMinutes(5));
      var ordered = ordered(firstOrderTimedOutExchange(), SOME_RETRY_ORDER);
      var lateResult = new ExchangeStateUpdater().apply(ordered, ordered.venueOrderResultSteps(1, UNFILLED_ORDER,
        later)).getLast().exchange();
      var repriced = new ExchangeStateUpdater().apply(lateResult, lateResult.venueOrderSteps(2, later)).getLast()
        .exchange();
      var failedAgain = new ExchangeStateUpdater().apply(repriced, repriced.venueOrderResultSteps(2, FAILED_ORDER,
        later)).getLast().exchange();

      // when
      var actual = failedAgain.openRecovery();

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldOfferTheReturnWhenEveryOrderFailedAfterTheSweepPosting() {
      // when
      var actual = orderFailedExchange().returnOffered();

      // then
      assertThat(actual).isTrue();
    }

    static Stream<Arguments> noReturn() {
      return Stream.of(
        Arguments.of("the Venue credit timed out", (Supplier<Exchange>) () -> creditFailedExchange()),
        Arguments.of("the sweep Posting timed out", (Supplier<Exchange>) () -> sweepPostingFailedExchange()),
        Arguments.of("a Venue Order timed out", (Supplier<Exchange>) () -> firstOrderTimedOutExchange()),
        Arguments.of("a Venue Order Posting timed out",
          (Supplier<Exchange>) () -> firstOrderPostingFailedExchange()),
        Arguments.of("the payout timed out", (Supplier<Exchange>) () -> payoutTimedOutExchange()),
        Arguments.of("nothing is left to sell back", (Supplier<Exchange>) () -> nothingToSellBackExchange()),
        Arguments.of("a return is ordered", (Supplier<Exchange>) () -> returnOrderedExchange()),
        Arguments.of("no address is held", (Supplier<Exchange>) () -> returnAddressMissingExchange()),
        Arguments.of("the sell-back is under way", (Supplier<Exchange>) () -> sellingBackExchange()),
        Arguments.of("the sell-back stopped", (Supplier<Exchange>) () -> sellBackTimedOutExchange()),
        Arguments.of("the sell-back's Posting stopped", (Supplier<Exchange>) () -> sellBackPostingFailedExchange()),
        Arguments.of("the shortfall waits", (Supplier<Exchange>) () -> shortfallPendingExchange()),
        Arguments.of("the shortfall was rejected", (Supplier<Exchange>) () -> shortfallSettledExchange(false)),
        Arguments.of("the surplus Posting stopped", (Supplier<Exchange>) () -> surplusPostingFailedExchange()),
        Arguments.of("no forward order sold anything", (Supplier<Exchange>) () -> nothingSoldAtTheCapExchange()),
        Arguments.of("a part conversion left nothing to sell back",
          (Supplier<Exchange>) () -> partConvertedWithNothingToSellBackExchange()),
        Arguments.of("a part conversion's next order timed out",
          (Supplier<Exchange>) () -> partConvertedOrderTimedOutExchange()));
    }

    static Stream<Arguments> partConversions() {
      return Stream.of(
        Arguments.of("a part fill, then a rejected order", (Supplier<Exchange>) () -> partConvertedExchange()),
        Arguments.of("a part fill, then the cap", (Supplier<Exchange>) () -> partConvertedAtTheCapExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("partConversions")
    void shouldOfferTheReturnAfterAPartConversion(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().returnOffered();

      // then
      assertThat(actual).isTrue();
    }

    static Stream<Arguments> payoutsThatCannotLand() {
      return Stream.of(
        Arguments.of("the payout failed", (Supplier<Exchange>) () -> payoutRefusedExchange()),
        Arguments.of("nothing was paid out", (Supplier<Exchange>) () -> nothingPaidOutExchange()),
        Arguments.of("a timed-out payout failed late", (Supplier<Exchange>) () -> paidOut(payoutTimedOutExchange(),
          FAILED_PAYOUT).getLast().exchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("payoutsThatCannotLand")
    void shouldOfferTheReturnWhenThePayoutCannotLand(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().returnOffered();

      // then
      assertThat(actual).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("noReturn")
    void shouldRefuseTheReturnUnlessNothingWasSold(String name, Supplier<Exchange> exchange) {
      // given
      var stopped = exchange.get();

      // when / then
      assertThatThrownBy(() -> stopped.orderRecovery(new RecoveryOrder("recovery-2", RecoveryAction.RETURN,
        SOME_RECOVERY_REASON), SOME_SWEEP_CLOCK))
        .isInstanceOf(RecoveryNotOfferedException.class);
    }

    @Test
    void shouldOfferTheReturnWhileAGuestAddressIsHeld() {
      // when
      var actual = returnAddressHeldExchange().returnOffered();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldReplayTheSameOrder() {
      // given
      var ordered = ordered(sweepPostingFailedExchange(), SOME_RETRY_ORDER);

      // when
      var actual = ordered.recoveryOrderedWith(SOME_RETRY_ORDER);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldRefuseTheKeyForAnotherOrder() {
      // given
      var ordered = ordered(sweepPostingFailedExchange(), SOME_RETRY_ORDER);

      // when / then
      assertThatThrownBy(() -> ordered.recoveryOrderedWith(new RecoveryOrder(SOME_RECOVERY_KEY, RecoveryAction.RETRY,
        "another reason")))
        .isInstanceOf(IdempotencyException.class);
    }

    @Test
    void shouldFindNoOrderForANewKey() {
      // when
      var actual = sweepPostingFailedExchange().recoveryOrderedWith(SOME_RETRY_ORDER);

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class WhenRetrying {

    @Test
    void shouldPostTheDepositUnderTheSecondReferenceAfterARefusal() {
      // given
      var ordered = ordered(postingRefusedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new DepositPostingRequested(SOME_EXCHANGE_ID,
          SOME_POSTING_REFERENCE + ":2", BTC_HALF)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostTheDepositAgainUnderTheSameReferenceAfterATimeout() {
      // given
      var ordered = ordered(postingFailedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE,
          BTC_HALF)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldScreenTheDepositAgainUnderTheSameReference() {
      // given
      var ordered = ordered(screeningFailedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE,
          SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, BTC_HALF)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSweepAgainUnderTheSecondReferenceAfterAFailure() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_RETRY_ORDER);
      var again = SweepTransfer.requested(SOME_SWEEP_REFERENCE + ":2", 2, BTC_HALF, SOME_FUNDING_ADDRESS);
      var retried = withStages(ordered, Exchange.Stage.SWEEP_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried.toBuilder().sweep(again).build(), new SweepRequested(SOME_EXCHANGE_ID,
          SOME_SWEEP_REFERENCE + ":2", BTC_HALF, SOME_FUNDING_ADDRESS)),
        new ExchangeChangeResult(carriedOut(retried.toBuilder().sweep(again).build()), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestATimedOutSweepAgainUnderTheSameReference() {
      // given
      var ordered = ordered(sweepTimedOutExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.SWEEP_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried, new SweepRequested(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, BTC_HALF,
          SOME_FUNDING_ADDRESS)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOnlyCarryOutTheOrderWhenTheSweepWasNeverRequested() {
      // given
      var ordered = ordered(sweepUnrequestedExchange(), SOME_RETRY_ORDER);
      var expected = List.of(new ExchangeChangeResult(carriedOut(ordered), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveAgainUnderTheSecondReferenceAfterAFailure() {
      // given
      var ordered = holdingMoveRefusedExchange().orderRecovery(SOME_RETRY_ORDER, SOME_HOLDING_MOVE_CLOCK).exchange();
      var again = HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE + ":2", 2, SOME_MOVED_AMOUNT,
        SOME_REFUND_FEE_ESTIMATE);
      var retried = withStagesAt(SOME_HOLDING_MOVE_TIME, ordered, Exchange.Stage.HOLDING_MOVE_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried.toBuilder().holdingMove(again).build(),
          new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE + ":2", SOME_MOVED_AMOUNT)),
        new ExchangeChangeResult(carriedOutAt(SOME_HOLDING_MOVE_TIME, retried.toBuilder().holdingMove(again).build()),
          null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_HOLDING_MOVE_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestATimedOutMoveAgainUnderTheSameReference() {
      // given
      var ordered = holdingMoveTimedOutExchange().orderRecovery(SOME_RETRY_ORDER, SOME_HOLDING_MOVE_CLOCK).exchange();
      var retried = withStagesAt(SOME_HOLDING_MOVE_TIME, ordered, Exchange.Stage.HOLDING_MOVE_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried, new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE,
          SOME_MOVED_AMOUNT)),
        new ExchangeChangeResult(carriedOutAt(SOME_HOLDING_MOVE_TIME, retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_HOLDING_MOVE_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldGoBackToWaitingForAnAddressWhenTheMoveWasNeverRequested() {
      // given
      var ordered = holdingMoveUnrequestedExchange().orderRecovery(SOME_RETRY_ORDER, SOME_HOLDING_MOVE_CLOCK)
        .exchange();
      var restarted = withStagesAt(SOME_HOLDING_MOVE_TIME, ordered, Exchange.Stage.REFUND_ADDRESS_MISSING);
      var expected = List.of(
        new ExchangeChangeResult(restarted, null),
        new ExchangeChangeResult(carriedOutAt(SOME_HOLDING_MOVE_TIME, restarted), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_HOLDING_MOVE_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefundAgainUnderTheSecondReferenceAfterAFailure() {
      // given
      var ordered = ordered(refundRefusedExchange(), SOME_RETRY_ORDER);
      var again = RefundTransfer.requested(SOME_REFUND_REFERENCE + ":2", 2, SOME_REFUNDED_AMOUNT,
        SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS);
      var retried = withStages(ordered, Exchange.Stage.REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried.toBuilder().refund(again).build(), new RefundRequested(SOME_EXCHANGE_ID,
          SOME_REFUND_REFERENCE + ":2", SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS, false)),
        new ExchangeChangeResult(carriedOut(retried.toBuilder().refund(again).build()), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestATimedOutRefundAgainUnderTheSameReference() {
      // given
      var ordered = ordered(refundTimedOutExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried, new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS, false)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOnlyCarryOutTheOrderWhenTheRefundWasNeverRequested() {
      // given
      var ordered = ordered(refundUnrequestedExchange(), SOME_RETRY_ORDER);
      var expected = List.of(new ExchangeChangeResult(carriedOut(ordered), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostTheRefundUnderTheSecondReferenceAfterARefusal() {
      // given
      var ordered = ordered(refundPostingRefusedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.REFUND_POSTING_TRIGGERED);
      var refund = Objects.requireNonNull(ordered.refund());
      var expected = List.of(
        new ExchangeChangeResult(retried, new RefundPostingRequested(SOME_EXCHANGE_ID,
          SOME_REFUND_POSTING_REFERENCE + ":2", BTC_HALF, refund.amount(), refund.withheld(), refund.networkFee(),
          false)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldWatchForTheVenueCreditAgainUnderTheSameReference() {
      // given
      var ordered = ordered(creditFailedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.VENUE_CREDIT_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE,
          Asset.BTC, SOME_SWEEP_HASH)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostTheSweepAgainUnderTheSameReferenceAfterATimeout() {
      // given
      var ordered = ordered(sweepPostingFailedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.SWEEP_POSTING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE,
          SOME_SWEPT_AMOUNT, SOME_SWEEP_FEE)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostTheSweepUnderTheSecondReferenceAfterARefusal() {
      // given
      var ordered = ordered(sweepPostingRefusedExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.SWEEP_POSTING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new SweepPostingRequested(SOME_EXCHANGE_ID,
          SOME_SWEEP_POSTING_REFERENCE + ":2", SOME_SWEPT_AMOUNT, SOME_SWEEP_FEE)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldNumberTheThirdAttemptAfterTwoRefusals() {
      // given
      var secondAttempt = retried(sweepPostingRefusedExchange());
      var refusedAgain = apply(secondAttempt, secondAttempt.sweepPostingSteps(PostingOutcome.REFUSED,
        SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = refusedAgain.sweepPostingReference();

      // then
      assertThat(actual).isEqualTo(SOME_SWEEP_POSTING_REFERENCE + ":3");
    }

    @Test
    void shouldRecordALateRefusalWithNoStageChange() {
      // given
      var timedOut = sweepPostingFailedExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .refusedPostings(List.of(SOME_SWEEP_POSTING_REFERENCE)).build(), null));

      // when
      var actual = apply(timedOut, timedOut.sweepPostingSteps(PostingOutcome.REFUSED, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldIgnoreASecondRefusalOfTheSameAttempt() {
      // given
      var refused = sweepPostingRefusedExchange();

      // when
      var actual = refused.sweepPostingSteps(SOME_SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRequestATimedOutVenueOrderAgainUnderTheSameReference() {
      // given
      var ordered = ordered(firstOrderTimedOutExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.VENUE_ORDER_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE,
          SOME_SWEPT_AMOUNT, Asset.ETH)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestTheNextOrderForTheSameAmountAfterAFailedOrder() {
      // given
      var ordered = ordered(orderFailedExchange(), SOME_RETRY_ORDER);
      var next = VenueOrder.requested(2, SECOND_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH);
      var orders = new ArrayList<>(ordered.venueOrders());
      orders.add(next);
      var retried = withStages(ordered.toBuilder().venueOrders(orders).build(), Exchange.Stage.VENUE_ORDER_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE,
          SOME_SWEPT_AMOUNT, Asset.ETH)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestTheNextOrderForTheRemainderAtTheCap() {
      // given
      var capped = new ExchangeStateUpdater().apply(firstOrderPostingExchange(),
        firstOrderPostingExchange().venueOrderPostingSteps(1, PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast()
        .exchange().stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
      var ordered = ordered(capped, SOME_RETRY_ORDER);
      var remainder = Objects.requireNonNull(capped.lastVenueOrder()).tradableRemainder();

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).getFirst().event();

      // then
      assertThat(actual).isEqualTo(new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE, remainder,
        Asset.ETH));
    }

    @Test
    void shouldPostAVenueOrderAgainUnderTheSameReferenceAfterATimeout() {
      // given
      var ordered = ordered(firstOrderPostingFailedExchange(), SOME_RETRY_ORDER);

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).getFirst().exchange()
        .venueOrderPostingReference(1);

      // then
      assertThat(actual).isEqualTo(FIRST_ORDER_POSTING_REFERENCE);
    }

    @Test
    void shouldPostAVenueOrderUnderTheSecondReferenceAfterARefusal() {
      // given
      var refused = apply(firstOrderPostingExchange(), firstOrderPostingExchange().venueOrderPostingSteps(1,
        PostingOutcome.REFUSED, SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = refused.venueOrderPostingReference(1);

      // then
      assertThat(actual).isEqualTo(FIRST_ORDER_POSTING_REFERENCE + ":2");
    }

    @Test
    void shouldRecordALateRefusalOfAVenueOrderPostingWithNoStageChange() {
      // given
      var timedOut = firstOrderPostingFailedExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .refusedPostings(List.of(FIRST_ORDER_POSTING_REFERENCE)).build(), null));

      // when
      var actual = apply(timedOut, timedOut.venueOrderPostingSteps(1, FIRST_ORDER_POSTING_REFERENCE,
        PostingOutcome.REFUSED, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestATimedOutPayoutAgainUnderTheSameReference() {
      // given
      var ordered = ordered(payoutTimedOutExchange(), SOME_RETRY_ORDER);
      var retried = withStages(ordered, Exchange.Stage.PAYOUT_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(retried, null),
        new ExchangeChangeResult(retried, new PayoutRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE,
          SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestAFailedPayoutUnderTheSecondReference() {
      // given
      var ordered = ordered(payoutRefusedExchange(), SOME_RETRY_ORDER);
      var reference = SOME_PAYOUT_REFERENCE + ":2";
      var retried = withStages(ordered, Exchange.Stage.PAYOUT_TRIGGERED).toBuilder()
        .payout(PayoutTransfer.requested(reference, 2, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS))
        .build();
      var expected = List.of(
        new ExchangeChangeResult(withStages(ordered, Exchange.Stage.PAYOUT_TRIGGERED), null),
        new ExchangeChangeResult(retried, new PayoutRequested(SOME_EXCHANGE_ID, reference, SOME_PAYOUT_AMOUNT,
          SOME_RECIPIENT_ADDRESS)),
        new ExchangeChangeResult(carriedOut(retried), null));

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestAFailedReturnUnderTheSecondReference() {
      // given
      var failed = returnSettledExchange(FAILED_RETURN);
      var ordered = ordered(failed, new RecoveryOrder("recovery-2", RecoveryAction.RETRY, SOME_RECOVERY_REASON));
      var reference = venueReturnReference(SOME_EXCHANGE_ID) + ":2";

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).get(1).event();

      // then
      assertThat(actual).isEqualTo(new VenueReturnRequested(SOME_EXCHANGE_ID, reference, SOME_SWEPT_AMOUNT,
        SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldBuildNoStepWithoutAnOpenRetry() {
      // when
      var actual = sweepPostingFailedExchange().retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

  }

  @Nested
  class WhenARestartRuns {

    private static final Clock LATER = Clock.offset(SOME_SWEEP_CLOCK, Duration.ofMinutes(1));

    @Test
    void shouldOfferNoOrderWhileARestartedSweepRuns() {
      // given
      var restarted = retried(sweepUnrequestedExchange());

      // when
      var offers = List.of(restarted.retryOffered(), restarted.refundOffered());

      // then
      assertThat(offers).containsExactly(false, false);
    }

    @Test
    void shouldOfferOrdersAgainOnceTheRestartedSweepFailedAgain() {
      // given
      var restarted = retried(sweepUnrequestedExchange());

      // when
      var actual = restarted.restartFailed(LATER);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.SWEEP_FAILED);
      assertThat(List.of(actual.exchange().retryOffered(), actual.exchange().refundOffered()))
        .containsExactly(true, true);
      assertThat(actual.event()).isNull();
    }

    @Test
    void shouldOfferARetryAgainOnceTheRestartedRefundFailedAgain() {
      // given
      var restarted = retried(refundUnrequestedExchange());
      var running = restarted.retryOffered();

      // when
      var actual = restarted.restartFailed(LATER);

      // then
      assertThat(List.of(running, actual.exchange().retryOffered())).containsExactly(false, true);
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
    }

    @Test
    void shouldRefuseToMarkAFailedRestartOutsideTheStopsThatRestart() {
      // when / then
      assertThatThrownBy(() -> refundPostingRefusedExchange().restartFailed(LATER))
        .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldWaitForAnAddressWhenARestartedRefundHasNoneOnFile() {
      // given
      var failed = screenedExchangeWithoutRefundAddress().failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK)
        .exchange();

      // when
      var actual = failed.stopWithoutRefundAddress(SOME_REFUND_REASON, LATER);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_ADDRESS_MISSING);
    }

    @Test
    void shouldShowTheAddressHeldAfterAFailedMove() {
      // when
      var actual = holdingMoveRefusedExchange().toBuilder().heldRefundAddress(SOME_REFUND_ADDRESS).build()
        .ownStageHoldsRefundAddress();

      // then
      assertThat(actual).isTrue();
    }
  }

  @Nested
  class WhenRefundingFromCustody {

    @Test
    void shouldRefundTheDepositFromTheDepositAddressAndCarryOutTheOrder() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER);

      // when
      var actual = apply(ordered, ordered.refundSteps(RefundReason.EXCHANGE_FAILED, SOME_REFUND_FEE_ESTIMATE,
        SOME_SWEEP_CLOCK));

      // then
      var refunding = actual.getLast().exchange();
      assertThat(refunding.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_TRIGGERED);
      assertThat(refunding.refundReason()).isEqualTo(RefundReason.EXCHANGE_FAILED);
      assertThat(refunding.recoveries().getLast().isCarriedOut()).isTrue();
      assertThat(actual.stream().map(ExchangeChangeResult::event).toList()).containsExactly(
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED, SOME_SWEEP_TIME),
        new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS,
          false),
        null);
    }

    @Test
    void shouldWaitForAnAddressAndCarryOutTheOrderWhenNoneIsOnFile() {
      // given
      var ordered = ordered(sweepRefusedExchange().toBuilder().refundAddress(null).build(), SOME_REFUND_ORDER);

      // when
      var actual = ordered.stopWithoutRefundAddress(RefundReason.EXCHANGE_FAILED, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_ADDRESS_MISSING);
      assertThat(actual.exchange().recoveries().getLast().isCarriedOut()).isTrue();
      assertThat(actual.event()).isEqualTo(new ExchangeStatusChanged(SOME_EXCHANGE_ID,
        Exchange.Status.REFUND_PENDING, SOME_SWEEP_TIME));
    }

    @Test
    void shouldCarryOutTheOrderWhenTheRefundCannotBeRequested() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER);

      // when
      var actual = ordered.failRefundRequest(RefundReason.EXCHANGE_FAILED, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
      assertThat(actual.exchange().recoveries().getLast().isCarriedOut()).isTrue();
    }

    @Test
    void shouldCarryOutTheOrderWhenNothingCanBeRefunded() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER);

      // when
      var actual = ordered.stopRefundUnavailable(RefundReason.EXCHANGE_FAILED, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_UNAVAILABLE);
      assertThat(actual.exchange().recoveries().getLast().isCarriedOut()).isTrue();
    }

    @Test
    void shouldLeaveNoOrderToCarryOutWhenNoneIsOpen() {
      // given
      var screened = screenedExchangeWithoutRefundAddress();

      // when
      var actual = screened.stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual.exchange().recoveries()).isEmpty();
    }

    static Stream<Arguments> refundsStillToRequest() {
      return Stream.of(
        Arguments.of("a refund is ordered after a failed sweep",
          (Supplier<Exchange>) () -> ordered(sweepRefusedExchange(), SOME_REFUND_ORDER)),
        Arguments.of("the refund was never requested", (Supplier<Exchange>) () -> refundUnrequestedExchange()),
        Arguments.of("an address is on file after a failed move",
          (Supplier<Exchange>) () -> holdingMoveRefusedExchange().toBuilder().refundAddress(SOME_REFUND_ADDRESS)
            .build()),
        Arguments.of("an address is on file and the move was never requested",
          (Supplier<Exchange>) () -> holdingMoveUnrequestedExchange().toBuilder()
            .refundAddress(SOME_REFUND_ADDRESS).build()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refundsStillToRequest")
    void shouldLeaveTheRefundUndecided(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().isRefundDecided();

      // then
      assertThat(actual).isFalse();
    }

    static Stream<Arguments> refundsDecided() {
      return Stream.of(
        Arguments.of("the refund failed", (Supplier<Exchange>) () -> refundRefusedExchange()),
        Arguments.of("an address is on file while the move has no result",
          (Supplier<Exchange>) () -> holdingMoveTimedOutExchange().toBuilder().refundAddress(SOME_REFUND_ADDRESS)
            .build()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refundsDecided")
    void shouldKeepTheRefundDecided(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().isRefundDecided();

      // then
      assertThat(actual).isTrue();
    }
  }

  @Nested
  class WhenReturningAConvertedDeposit {

    @Test
    void shouldSellBackTheProceedsLessTheirVenueFees() {
      // given
      var ordered = sellBackOrderedExchange();
      var entered = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED);
      var sellBack = VenueOrder.requested(2, SECOND_ORDER_REFERENCE, SOME_SELL_BACK_AMOUNT, Asset.BTC);
      var recorded = entered.toBuilder().venueOrders(List.of(ordered.venueOrders().getFirst(), sellBack)).build();
      var expected = List.of(
        new ExchangeChangeResult(entered, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(recorded, new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE,
          SOME_SELL_BACK_AMOUNT, Asset.BTC)),
        new ExchangeChangeResult(carriedOut(recorded), null));

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSellBackWhenNothingWasPaidOut() {
      // given
      var ordered = ordered(nothingPaidOutExchange(), SOME_RETURN_ORDER);

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.lastSellBack()).isEqualTo(VenueOrder.requested(2, SECOND_ORDER_REFERENCE,
        SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldWaitForAnAddressBeforeSellingBackWhenNoneIsOnFile() {
      // given
      var ordered = ordered(payoutRefusedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var missing = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING);
      var expected = List.of(
        new ExchangeChangeResult(missing, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(carriedOut(missing), null));

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSellBackOnceTheOperatorGaveAnAddress() {
      // given
      var given = convertedReturnAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = apply(given, given.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.lastSellBack()).isEqualTo(VenueOrder.requested(2, SECOND_ORDER_REFERENCE,
        SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldSellBackForTheHeldAddressOnAReturnOrder() {
      // given
      var held = convertedReturnAddressMissingExchange().giveRefundAddress(SOME_HELD_REFUND_ADDRESS,
        SOME_REFUND_ADDRESS_KEY).exchange();
      var ordered = ordered(held, new RecoveryOrder("recovery-2", RecoveryAction.RETURN, SOME_RECOVERY_REASON));

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.refundAddress()).isEqualTo(SOME_HELD_REFUND_ADDRESS);
    }

    @Test
    void shouldNotSellBackWithoutAReturnOrder() {
      // when
      var actual = payoutRefusedExchange().sellBackSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldNotScreenAConvertedReturnWaitingForItsSellBack() {
      // given
      var given = convertedReturnAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = given.venueReturnScreeningSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class WhenReturningAPartConvertedDeposit {

    @Test
    void shouldSellBackTheProceedsAfterTheLastForwardOrder() {
      // given
      var ordered = ordered(partConvertedExchange(), SOME_RETURN_ORDER);
      var entered = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED);
      var sellBack = VenueOrder.requested(3, venueOrderReference(SOME_EXCHANGE_ID, 3), PART_SELL_BACK_AMOUNT,
        Asset.BTC);
      var recorded = entered.toBuilder().venueOrders(List.of(ordered.venueOrders().get(0),
        ordered.venueOrders().get(1), sellBack)).build();
      var expected = List.of(
        new ExchangeChangeResult(entered, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(recorded, new VenueOrderRequested(SOME_EXCHANGE_ID,
          venueOrderReference(SOME_EXCHANGE_ID, 3), PART_SELL_BACK_AMOUNT, Asset.BTC)),
        new ExchangeChangeResult(carriedOut(recorded), null));

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSellBackAfterAStopAtTheCap() {
      // given
      var ordered = ordered(partConvertedAtTheCapExchange(), SOME_RETURN_ORDER);
      var entered = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED);
      var expected = carriedOut(entered.toBuilder().venueOrders(List.of(ordered.venueOrders().getFirst(),
        VenueOrder.requested(2, SECOND_ORDER_REFERENCE, PART_SELL_BACK_AMOUNT, Asset.BTC))).build());

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldNotReturnAPartConvertedDepositWithoutSellingBack() {
      // given
      var ordered = ordered(partConvertedExchange(), SOME_RETURN_ORDER);

      // when
      var actual = ordered.venueReturnScreeningSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldWaitForAnAddressBeforeSellingBackAPartConvertedDeposit() {
      // given
      var ordered = ordered(partConvertedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var missing = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING);
      var expected = List.of(
        new ExchangeChangeResult(missing, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(carriedOut(missing), null));

      // when
      var actual = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSellBackAPartConvertedDepositOnceTheOperatorGaveAnAddress() {
      // given
      var ordered = ordered(partConvertedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var missing = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
      var given = missing.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
      var expected = withStages(given, Exchange.Stage.VENUE_SELL_BACK_TRIGGERED).toBuilder()
        .venueOrders(List.of(given.venueOrders().get(0), given.venueOrders().get(1),
          VenueOrder.requested(3, venueOrderReference(SOME_EXCHANGE_ID, 3), PART_SELL_BACK_AMOUNT, Asset.BTC)))
        .build();

      // when
      var actual = apply(given, given.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldReadAsReturningTheConvertedDepositOnceOrdered() {
      // given
      var ordered = ordered(partConvertedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var missing = apply(ordered, ordered.sellBackSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = missing.returnsConvertedDeposit();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotReadAReturnBeforeAnyConversionAsConverted() {
      // when
      var actual = returnAddressMissingExchange().returnsConvertedDeposit();

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class WhenReturningFromTheVenue {

    @Test
    void shouldReturnTheSweptAmountToTheRefundAddress() {
      // given
      var ordered = returnOrderedExchange();
      var reference = venueReturnReference(SOME_EXCHANGE_ID);
      var failedStage = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_RETURN_TRIGGERED);
      var recorded = failedStage.toBuilder()
        .venueReturn(VenueReturnTransfer.requested(reference, 1, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS))
        .build();
      var expected = List.of(
        new ExchangeChangeResult(failedStage, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(recorded, new VenueReturnRequested(SOME_EXCHANGE_ID, reference, SOME_SWEPT_AMOUNT,
          SOME_REFUND_ADDRESS)),
        new ExchangeChangeResult(carriedOut(recorded), null));

      // when
      var actual = apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRoundTheReturnDownToTheVenuesDecimals() {
      // given
      var swept = new CryptoAmount(new BigDecimal("1.123456789012"), Asset.ETH);
      var exchange = orderFailedExchange().toBuilder()
        .sweep(new SweepTransfer("sweep", 1, swept, "0xabc", TransferState.COMPLETED, "0xhash",
          new CryptoAmount(new BigDecimal("0.0001"), Asset.ETH)))
        .build();

      // when
      var actual = exchange.venueReturnAmount();

      // then
      assertThat(actual).isEqualTo(new CryptoAmount(new BigDecimal("1.12345678"), Asset.ETH));
    }

    @Test
    void shouldCarryWhatTheRoundingLeftAtTheVenueIntoTheReturnsPosting() {
      // given
      var swept = new CryptoAmount(new BigDecimal("1.123456789012"), Asset.ETH);
      var failed = orderFailedExchange().toBuilder()
        .sweep(new SweepTransfer("sweep", 1, swept, "0xabc", TransferState.COMPLETED, "0xhash",
          new CryptoAmount(new BigDecimal("0.0001"), Asset.ETH)))
        .build();
      var ordered = ordered(failed, SOME_RETURN_ORDER);
      var returning = apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
      var returned = apply(returning, returning.venueReturnResultSteps(PayoutResult.completed(
        returning.venueReturnAmount(), SOME_BINANCE_WITHDRAWAL_ID, SOME_RETURN_HASH,
        new CryptoAmount(new BigDecimal("0.0004"), Asset.ETH)), SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = returned.requestVenueReturnPosting(SOME_SWEEP_CLOCK).event();

      // then
      assertThat(actual).isInstanceOfSatisfying(VenueReturnPostingRequested.class, event -> assertThat(
        event.leftover()).isEqualTo(new CryptoAmount(new BigDecimal("0.000000009012"), Asset.ETH)));
    }

    @Test
    void shouldWaitForAnAddressWhenNoneIsOnFile() {
      // given
      var ordered = ordered(orderFailedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var missing = withStages(ordered.toBuilder().refundReason(RefundReason.EXCHANGE_FAILED).build(),
        Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING);
      var expected = List.of(
        new ExchangeChangeResult(missing, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(carriedOut(missing), null));

      // when
      var actual = apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldReleaseAHeldAddressOnAReturnOrder() {
      // given
      var ordered = ordered(returnAddressHeldExchange(), new RecoveryOrder("recovery-2", RecoveryAction.RETURN,
        SOME_RECOVERY_REASON));

      // when
      var actual = apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.venueReturn()).isEqualTo(VenueReturnTransfer.requested(venueReturnReference(SOME_EXCHANGE_ID),
        1, SOME_SWEPT_AMOUNT, SOME_HELD_REFUND_ADDRESS));
    }

    @Test
    void shouldHoldTheGuestsAddressWithoutSignalling() {
      // given
      var missing = returnAddressMissingExchange();
      var expected = new ExchangeChangeResult(missing.toBuilder().heldRefundAddress(SOME_HELD_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build(), null);

      // when
      var actual = missing.giveRefundAddress(SOME_HELD_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseASecondGuestAddress() {
      // given
      var held = returnAddressHeldExchange();

      // when / then
      assertThatThrownBy(() -> held.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(
        "0a0b9e43-5a33-4b3e-9b8a-6a3a2f9f6c11")))
        .isInstanceOf(RefundAddressNotWantedException.class);
    }

    @Test
    void shouldLetTheOperatorReplaceAHeldAddressAndSignal() {
      // given
      var held = returnAddressHeldExchange();

      // when
      var actual = held.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeChangeResult(held.toBuilder()
        .refundAddress(SOME_REFUND_ADDRESS_ORDER.refundAddress()).refundAddressKey(null)
        .refundAddressOrders(List.of(SOME_REFUND_ADDRESS_ORDER)).heldRefundAddress(null).build(),
        new RefundAddressGiven(SOME_EXCHANGE_ID)));
    }

    @Test
    void shouldReturnAtOnceOnceTheOperatorGaveAnAddress() {
      // given
      var given = returnAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = apply(given, given.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange().getCurrentState();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.VENUE_RETURN_TRIGGERED);
    }

    @Test
    void shouldCompleteTheReturnRefunded() {
      // given
      var returning = returningExchange();
      var settled = returning.toBuilder().venueReturn(Objects.requireNonNull(returning.venueReturn())
        .settled(COMPLETED_RETURN)).build();
      var expected = List.of(new ExchangeChangeResult(withStages(settled, Exchange.Stage.VENUE_RETURN_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUNDED, SOME_SWEEP_TIME)));

      // when
      var actual = apply(returning, returning.venueReturnResultSteps(COMPLETED_RETURN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStopAFailedReturn() {
      // given
      var returning = returningExchange();
      var settled = returning.toBuilder().venueReturn(Objects.requireNonNull(returning.venueReturn())
        .settled(FAILED_RETURN)).build();
      var expected = List.of(new ExchangeChangeResult(withStages(settled, Exchange.Stage.VENUE_RETURN_FAILED), null));

      // when
      var actual = apply(returning, returning.venueReturnResultSteps(FAILED_RETURN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordALateFailureAfterATimeout() {
      // given
      var timedOut = returnTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .venueReturn(Objects.requireNonNull(timedOut.venueReturn()).settled(FAILED_RETURN)).build(), null));

      // when
      var actual = apply(timedOut, timedOut.venueReturnResultSteps(FAILED_RETURN, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostWhatTheGuestReceivedAndTheNetworkFee() {
      // given
      var returned = returnSettledExchange(COMPLETED_RETURN);
      var expected = new ExchangeChangeResult(withStages(returned, Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED),
        new VenueReturnPostingRequested(SOME_EXCHANGE_ID, venueReturnPostingReference(SOME_EXCHANGE_ID),
          SOME_RETURNED, SOME_RETURN_FEE,
          SOME_RETURN_LEFTOVER));

      // when
      var actual = returned.requestVenueReturnPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFinishWhenTheReturnIsPosted() {
      // given
      var posting = returnPostingExchange(COMPLETED_RETURN);

      // when
      var actual = apply(posting, posting.venueReturnPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast()
        .exchange().getCurrentState();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.VENUE_RETURN_POSTING_COMPLETED);
    }

    @Test
    void shouldApplyALatePostingAfterARefusal() {
      // given
      var refused = apply(returnPostingExchange(COMPLETED_RETURN), returnPostingExchange(COMPLETED_RETURN)
        .venueReturnPostingSteps(PostingOutcome.REFUSED, SOME_SWEEP_CLOCK)).getLast().exchange();
      var expected = List.of(new ExchangeChangeResult(withStages(refused,
        Exchange.Stage.VENUE_RETURN_POSTING_COMPLETED), null));

      // when
      var actual = apply(refused, refused.venueReturnPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldListTheReturnAmongTheTransfers() {
      // given
      var returned = returnSettledExchange(COMPLETED_RETURN);

      // when
      var actual = returned.transfers().getLast();

      // then
      assertThat(actual).isEqualTo(ExchangeTransfer.of(Objects.requireNonNull(returned.venueReturn())));
    }

    @Test
    void shouldReadTheFailedReturnAsDelayed() {
      // when
      var actual = returnSettledExchange(FAILED_RETURN).isDelayed();

      // then
      assertThat(actual).isTrue();
    }
  }

  private static List<ExchangeChangeResult> apply(Exchange exchange,
    List<Function<Exchange, ExchangeChangeResult>> steps) {
    return new ExchangeStateUpdater().apply(exchange, steps);
  }

  private static Exchange carriedOutAt(Instant at, Exchange exchange) {
    var recoveries = new ArrayList<>(exchange.recoveries());
    recoveries.set(recoveries.size() - 1, recoveries.getLast().carriedOut(at));
    return exchange.toBuilder().recoveries(recoveries).build();
  }

  private static Exchange withStagesAt(Instant at, Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, at));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }

  private static Exchange carriedOut(Exchange exchange) {
    var recoveries = new ArrayList<>(exchange.recoveries());
    recoveries.set(recoveries.size() - 1, recoveries.getLast().carriedOut(SOME_SWEEP_TIME));
    return exchange.toBuilder().recoveries(recoveries).build();
  }

  private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, SOME_SWEEP_TIME));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }
}
