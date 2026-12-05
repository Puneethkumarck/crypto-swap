package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_VENUE_FEES;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.convertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutEntered;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

// The payout of the converted proceeds to the Recipient Address and its Posting (#28).
class ExchangePayoutTest {

  @Nested
  class WhenWorkingOutTheAmount {

    // 8.1234 ETH less the 0.0081234 ETH Venue fee, times 0.995: 8.074700217, rounded down to 8 decimals.
    @Test
    void shouldPayTheProceedsLessTheVenueFeeAndTheMarginRoundedDown() {
      // when
      var actual = convertedExchange().payoutAmount(SOME_MARGIN);

      // then
      assertThat(actual).isEqualTo(SOME_PAYOUT_AMOUNT);
    }

    // (4.8 - 0.0048) + (3.04 - 0.00304) = 7.83216 ETH, times 0.995: 7.7929992.
    @Test
    void shouldAddUpTheProceedsOfEveryCompletedOrder() {
      // given
      var converted = posted(posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2), 2);

      // when
      var actual = converted.payoutAmount(SOME_MARGIN);

      // then
      assertThat(actual).isEqualTo(eth("7.79299920"));
    }

    // A token pays out to its own decimals: (1500.2 - 1.5002) x 0.995 = 1491.206301 USDT, 6 decimals, not 8.
    @Test
    void shouldRoundATokenPayoutDownToItsDecimals() {
      // given
      var converted = convertedToUsdt("1500.2", "1.5002");

      // when
      var actual = converted.payoutAmount(SOME_MARGIN);

      // then
      assertThat(actual).isEqualTo(new CryptoAmount(new BigDecimal("1491.206301"), Asset.USDT));
    }

    @Test
    void shouldPayAllTheNetProceedsWithAMarginOfZero() {
      // when
      var actual = convertedExchange().payoutAmount(new Margin(BigDecimal.ZERO));

      // then
      assertThat(actual).isEqualTo(eth("8.11527660"));
    }

    static Stream<Arguments> notConverted() {
      return Stream.of(
        Arguments.of("an order waiting for its Posting", (Supplier<Exchange>) () -> firstOrderPostingExchange()),
        Arguments.of("a part fill to re-price",
          (Supplier<Exchange>) () -> posted(firstOrderPostingExchange(), 1)),
        Arguments.of("a second order requested", (Supplier<Exchange>) () -> secondOrderingExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notConverted")
    void shouldRefuseBeforeTheConversionHasEnded(String name, Supplier<Exchange> exchange) {
      // when / then
      assertThatThrownBy(() -> exchange.get().payoutAmount(SOME_MARGIN))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageStartingWith("Exchange %s has not converted its deposit".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldHaveConvertedOnceTheLastOrderIsPostedWithNothingLeft() {
      // when
      var actual = List.of(convertedExchange().hasConverted(), firstOrderSettledExchange(PART_FILLED_ORDER)
        .hasConverted());

      // then
      assertThat(actual).isEqualTo(List.of(true, false));
    }

    @Test
    void shouldGiveTheGrossProceedsOfTheCompletedOrders() {
      // when
      var actual = convertedExchange().grossProceeds();

      // then
      assertThat(actual).isEqualTo(eth("8.1234"));
    }

    @Test
    void shouldGiveTheVenueFeesOfTheCompletedOrder() {
      // when
      var actual = convertedExchange().venueFees();

      // then
      assertThat(actual).isEqualTo(eth("0.0081234"));
    }

    // 0.0048 + 0.00304 ETH.
    @Test
    void shouldAddUpTheVenueFeesOfEveryCompletedOrder() {
      // given
      var converted = posted(posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2), 2);

      // when
      var actual = converted.venueFees();

      // then
      assertThat(actual).isEqualTo(eth("0.00784"));
    }
  }

  @Nested
  class WhenRequestingThePayout {

    @Test
    void shouldMoveToSendingThenRecordThePayoutAndRequestIt() {
      // given
      var converted = convertedExchange();
      var sending = withStages(converted, Exchange.Stage.PAYOUT_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(sending, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.SENDING,
          SOME_SWEEP_TIME)),
        new ExchangeChangeResult(sending.toBuilder().payout(PayoutTransfer.requested(SOME_PAYOUT_REFERENCE,
          SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)).build(),
          new PayoutRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)));

      // when
      var actual = payoutEntered(converted);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldDeriveTheReferenceFromTheExchangeIdAndTheStage() {
      // when
      var actual = payingOutExchange().payout().reference();

      // then
      assertThat(actual).isEqualTo(SOME_EXCHANGE_ID + ":PAYOUT_TRIGGERED");
    }

    @Test
    void shouldRefuseToRecordThePayoutTwice() {
      // given
      var payingOut = payingOutExchange();

      // when / then
      assertThatThrownBy(() -> payingOut.recordPayout(SOME_PAYOUT_AMOUNT))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s is not waiting for its payout to be recorded".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseToEnterThePayoutBeforeTheConversionEnded() {
      // given
      var posting = firstOrderPostingExchange();

      // when / then
      assertThatThrownBy(() -> new ExchangeStateUpdater().apply(posting,
        posting.payoutSteps(SOME_PAYOUT_AMOUNT, SOME_SWEEP_CLOCK)))
        .isInstanceOf(ExchangeStateMachineException.class);
    }

    // Nothing to pay out: Sending, in the payout's failed Stage, with no payout, for an operator.
    @Test
    void shouldStopInSendingWithNoPayoutWhenThereIsNothingToPayOut() {
      // given
      var converted = convertedExchange();
      var expected = new ExchangeChangeResult(withStages(converted, Exchange.Stage.PAYOUT_FAILED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.SENDING, SOME_SWEEP_TIME));

      // when
      var actual = converted.stopPayout(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldBeDelayedOnceThePayoutStopped() {
      // when
      var actual = convertedExchange().stopPayout(SOME_SWEEP_CLOCK).exchange().isDelayed();

      // then
      assertThat(actual).isTrue();
    }
  }

  @Nested
  class WhenThePayoutSettles {

    @Test
    void shouldRecordACompletedPayoutAndMoveToFinished() {
      // given
      var payingOut = payingOutExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(payingOut.toBuilder()
        .payout(payingOut.payout().settled(COMPLETED_PAYOUT)).build(), Exchange.Stage.PAYOUT_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED, SOME_SWEEP_TIME)));

      // when
      var actual = paidOut(payingOut, COMPLETED_PAYOUT);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordWhatTheGuestReceived() {
      // when
      var actual = paidOutExchange().payout();

      // then
      assertThat(List.of(actual.state(), actual.paidOut(), actual.networkFee()))
        .isEqualTo(List.of(TransferState.COMPLETED, SOME_PAID_OUT, SOME_PAYOUT_FEE));
    }

    @Test
    void shouldFailTheStepInSendingForAFailedPayout() {
      // given
      var payingOut = payingOutExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(payingOut.toBuilder()
        .payout(payingOut.payout().settled(FAILED_PAYOUT)).build(), Exchange.Stage.PAYOUT_FAILED), null));

      // when
      var actual = paidOut(payingOut, FAILED_PAYOUT);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldCompleteThePayoutWhenReportedAfterTheTimeout() {
      // given
      var timedOut = payoutTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(timedOut.toBuilder()
        .payout(timedOut.payout().settled(COMPLETED_PAYOUT)).build(), Exchange.Stage.PAYOUT_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED, SOME_SWEEP_TIME)));

      // when
      var actual = paidOut(timedOut, COMPLETED_PAYOUT);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOnlyRecordAFailureReportedAfterTheTimeout() {
      // given
      var timedOut = payoutTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .payout(timedOut.payout().settled(FAILED_PAYOUT)).build(), null));

      // when
      var actual = paidOut(timedOut, FAILED_PAYOUT);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheStepAndKeepThePayoutRequestedWhenNoResultCameInTime() {
      // given
      var payingOut = payingOutExchange();
      var expected = new ExchangeChangeResult(withStages(payingOut, Exchange.Stage.PAYOUT_FAILED), null);

      // when
      var actual = payingOut.failPayout(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    static Stream<Arguments> notAwaiting() {
      return Stream.of(
        Arguments.of("paid out", (Supplier<Exchange>) () -> paidOutExchange()),
        Arguments.of("reported failed", (Supplier<Exchange>) () -> payoutRefusedExchange()),
        Arguments.of("converted", (Supplier<Exchange>) () -> convertedExchange()),
        Arguments.of("stopped with nothing to pay out",
          (Supplier<Exchange>) () -> convertedExchange().stopPayout(SOME_SWEEP_CLOCK).exchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notAwaiting")
    void shouldTakeNoStepOnceThePayoutIsReportedOrWhenNoneWasRequested(String name, Supplier<Exchange> exchange) {
      // when
      var actual = exchange.get().payoutResultSteps(COMPLETED_PAYOUT, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldAwaitThePayoutOnlyWhenRequestedOrTimedOut() {
      // when
      var actual = Stream.of(payingOutExchange(), payoutTimedOutExchange(), paidOutExchange(),
        payoutRefusedExchange(), convertedExchange()).map(Exchange::awaitsPayout).toList();

      // then
      assertThat(actual).isEqualTo(List.of(true, true, false, false, false));
    }
  }

  @Nested
  class WhenPostingThePayout {

    // Within Finished: no Status change, only the request to ledger-service.
    @Test
    void shouldRequestThePostingOfWhatTheGuestReceivedTheFeesAndTheMargin() {
      // given
      var paid = paidOutExchange();
      var expected = new ExchangeChangeResult(withStages(paid, Exchange.Stage.PAYOUT_POSTING_TRIGGERED),
        new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, SOME_PAID_OUT, SOME_PAYOUT_FEE,
          SOME_PAYOUT_VENUE_FEES, SOME_PAYOUT_MARGIN));

      // when
      var actual = paid.requestPayoutPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    // Two orders: 7.84 ETH of proceeds and 0.00784 ETH of Venue fees. The payout of 7.7929992 ETH less its 0.0004 ETH
    // fee is 7.7925992 ETH paid out, so the Margin is 7.84 - 7.7925992 - 0.0004 - 0.00784 = 0.0391608 ETH.
    @Test
    void shouldWithholdTheVenueFeesOfEveryCompletedOrderAndKeepOnlyTheMargin() {
      // given
      var converted = posted(posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2), 2);
      var payingOut = payoutEntered(converted).getLast().exchange();
      var paid = paidOut(payingOut, PayoutResult.completed(eth("7.7929992"), SOME_BINANCE_WITHDRAWAL_ID,
        SOME_PAYOUT_HASH, SOME_PAYOUT_FEE)).getLast().exchange();
      var expected = new ExchangeChangeResult(withStages(paid, Exchange.Stage.PAYOUT_POSTING_TRIGGERED),
        new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, eth("7.7925992"), SOME_PAYOUT_FEE,
          eth("0.00784"), eth("0.0391608")));

      // when
      var actual = paid.requestPayoutPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToRequestThePostingWithoutAConfirmedPayout() {
      // given
      var payingOut = payingOutExchange();

      // when / then
      assertThatThrownBy(() -> payingOut.requestPayoutPosting(SOME_SWEEP_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class);
    }

    static Stream<Arguments> awaitingThePosting() {
      return Stream.of(
        Arguments.of("requested", (Supplier<Exchange>) () -> payoutPostingExchange()),
        Arguments.of("timed out or refused", (Supplier<Exchange>) () -> payoutPostingFailedExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("awaitingThePosting")
    void shouldCompleteThePostingWhenPosted(String name, Supplier<Exchange> exchange) {
      // given
      var awaiting = exchange.get();
      var expected = List.of(new ExchangeChangeResult(withStages(awaiting, Exchange.Stage.PAYOUT_POSTING_COMPLETED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(awaiting, awaiting.payoutPostingSteps(PostingOutcome.POSTED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailThePostingWithinFinishedWhenRefused() {
      // given
      var posting = payoutPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting, Exchange.Stage.PAYOUT_POSTING_FAILED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.payoutPostingSteps(PostingOutcome.REFUSED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    static Stream<Arguments> noStep() {
      return Stream.of(
        Arguments.of("posted, recorded", (Supplier<Exchange>) () -> payoutPostedExchange(), PostingOutcome.POSTED),
        Arguments.of("posted, refused", (Supplier<Exchange>) () -> payoutPostedExchange(), PostingOutcome.REFUSED),
        Arguments.of("failed, refused", (Supplier<Exchange>) () -> payoutPostingFailedExchange(),
          PostingOutcome.REFUSED),
        Arguments.of("paid out, recorded", (Supplier<Exchange>) () -> paidOutExchange(), PostingOutcome.POSTED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("noStep")
    void shouldTakeNoStepOutsideThePostingOrOnceDecided(String name, Supplier<Exchange> exchange,
      PostingOutcome outcome) {
      // when
      var actual = exchange.get().payoutPostingSteps(outcome, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    // The Guest has the coins: a Posting that failed alerts an operator but does not show the Exchange delayed.
    @Test
    void shouldStayFinishedAndNotDelayedWhenThePostingFailed() {
      // given
      var failed = payoutPostingFailedExchange();

      // when
      var actual = List.of(failed.status(), failed.isDelayed());

      // then
      assertThat(actual).isEqualTo(List.of(Exchange.Status.FINISHED, false));
    }

    @Test
    void shouldEnterTheSixPayoutStagesInOrder() {
      // given
      var converted = convertedExchange().stageHistory().size();

      // when
      var actual = payoutPostedExchange().stageHistory().stream().skip(converted).map(StageHistory::stage).toList();

      // then
      assertThat(actual).isEqualTo(List.of(Exchange.Stage.PAYOUT_TRIGGERED, Exchange.Stage.PAYOUT_COMPLETED,
        Exchange.Stage.PAYOUT_POSTING_TRIGGERED, Exchange.Stage.PAYOUT_POSTING_COMPLETED));
    }
  }

  // An Exchange of 0.5 BTC for USDT, its deposit sold in full in one Venue Order for the proceeds less the fee, and
  // that order posted: converted.
  private static Exchange convertedToUsdt(String proceeds, String fee) {
    var pair = new Pair(Asset.BTC, Asset.USDT);
    var request = createExchangeBuilder().pair(pair).build();
    var estimate = new Estimate(pair, Side.SEND, cryptoAmount("0.5", Asset.BTC), cryptoAmount("1490", Asset.USDT),
      BTC_ETH_LIMITS);
    var created = Exchange.createNew(new NewExchange(SOME_EXCHANGE_ID, request, estimate, SOME_DEPOSIT_ADDRESS),
      SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var updater = new ExchangeStateUpdater();
    var confirmed = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var postedDeposit = DepositPostingFixtures.posted(confirmed.requestPosting(SOME_POSTING_CLOCK).exchange(),
      PostingOutcome.POSTED).getLast().exchange();
    var screened = screened(postedDeposit.requestScreening(SOME_SCREENING_CLOCK).exchange(),
      ScreeningDecision.PROCEED).getLast().exchange();
    var swept = swept(sweepEntered(screened).getLast().exchange(), COMPLETED_SWEEP).getLast().exchange();
    var crediting = swept.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var sweepPosting = credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
    var sweepPosted = updater.apply(sweepPosting, sweepPosting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    var filled = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0.5"), btc("0"), btc("0"),
      new CryptoAmount(new BigDecimal(proceeds), Asset.USDT), new CryptoAmount(new BigDecimal(fee), Asset.USDT));
    return posted(posting(settled(ordering(sweepPosted, 1), 1, filled), 1), 1);
  }

  // The Exchange with these Stages added to its history at the fixtures' sweep time.
  private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, SOME_SWEEP_TIME));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }
}
