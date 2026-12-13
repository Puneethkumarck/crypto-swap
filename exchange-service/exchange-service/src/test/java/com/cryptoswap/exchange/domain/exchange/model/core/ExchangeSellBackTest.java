package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.EVEN_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.PART_FILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.REMAINDER_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORTFALL_REASON;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_REMAINDER;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SHORTFALL;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SURPLUS;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SURPLUS_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.UNFILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPosted;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettled;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellingBackExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallOrigin;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallPendingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.soldBackSettled;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingReference;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.PART_SHORTFALL;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partSellBackPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_VENUE_FEES;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retried;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ExchangeSellBackTest {

  private static final String THIRD_ORDER_REFERENCE = SOME_EXCHANGE_ID + ":VENUE_ORDER_TRIGGERED:3";
  private static final String THIRD_ORDER_POSTING_REFERENCE = SOME_EXCHANGE_ID + ":VENUE_ORDER_POSTING_TRIGGERED:3";

  @Nested
  class WhenTheSellBackSettles {

    @Test
    void shouldRecordAFilledSellBackAsCompleted() {
      // given
      var selling = sellingBackExchange();
      var completed = withStages(settledAs(selling, SHORT_SELL_BACK), Exchange.Stage.VENUE_SELL_BACK_COMPLETED);

      // when
      var actual = apply(selling, selling.sellBackResultSteps(SHORT_SELL_BACK, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(new ExchangeChangeResult(completed, null)));
    }

    @Test
    void shouldStopASellBackThatSoldNothing() {
      // given
      var selling = sellingBackExchange();
      var completed = withStages(settledAs(selling, UNFILLED_SELL_BACK), Exchange.Stage.VENUE_SELL_BACK_COMPLETED);
      var expected = List.of(new ExchangeChangeResult(completed, null), new ExchangeChangeResult(withStages(
        completed, Exchange.Stage.VENUE_SELL_BACK_FAILED), null));

      // when
      var actual = apply(selling, selling.sellBackResultSteps(UNFILLED_SELL_BACK, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStopARejectedSellBack() {
      // given
      var selling = sellingBackExchange();
      var failed = withStages(settledAs(selling, FAILED_ORDER), Exchange.Stage.VENUE_SELL_BACK_FAILED);

      // when
      var actual = apply(selling, selling.sellBackResultSteps(FAILED_ORDER, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(new ExchangeChangeResult(failed, null)));
    }

    @Test
    void shouldRecordALateRejectionAfterATimeoutWithNoStageChange() {
      // given
      var timedOut = sellBackTimedOutExchange();

      // when
      var actual = apply(timedOut, timedOut.sellBackResultSteps(FAILED_ORDER, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).singleElement().satisfies(result -> {
        assertThat(result.event()).isNull();
        assertThat(result.exchange().getCurrentState()).isEqualTo(Exchange.Stage.VENUE_SELL_BACK_FAILED);
        assertThat(Objects.requireNonNull(result.exchange().lastSellBack()).state())
          .isEqualTo(VenueOrderState.FAILED);
      });
    }

    @Test
    void shouldApplyALateFillAfterATimeout() {
      // given
      var timedOut = sellBackTimedOutExchange();

      // when
      var actual = apply(timedOut, timedOut.sellBackResultSteps(SHORT_SELL_BACK, SOME_SWEEP_CLOCK)).getLast()
        .exchange().getCurrentState();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.VENUE_SELL_BACK_COMPLETED);
    }

    @Test
    void shouldIgnoreASecondResult() {
      // given
      var settled = sellBackSettledExchange(SHORT_SELL_BACK);

      // when
      var actual = settled.sellBackResultSteps(FAILED_ORDER, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldLeaveTheSellBackOutOfWhatIsSoldBack() {
      // when
      var actual = sellBackSettledExchange(SHORT_SELL_BACK).sellBackAmount();

      // then
      assertThat(actual).isEqualTo(SOME_SELL_BACK_AMOUNT);
    }

    @Test
    void shouldLeaveTheSellBackOutOfTheForwardVenueFees() {
      // when
      var actual = sellBackSettledExchange(SHORT_SELL_BACK).venueFees();

      // then
      assertThat(actual).isEqualTo(SOME_PAYOUT_VENUE_FEES);
    }
  }

  @Nested
  class WhenRetryingTheSellBack {

    @Test
    void shouldRequestATimedOutSellBackAgainUnderTheSameReference() {
      // when
      var actual = retried(sellBackTimedOutExchange());

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, Exchange::lastSellBack).containsExactly(
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED, VenueOrder.requested(2, SECOND_ORDER_REFERENCE,
          SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldRequestTheNextSellBackForTheSameAmountAfterARejection() {
      // given
      var rejected = sellBackSettledExchange(FAILED_ORDER);

      // when
      var actual = retryEvent(rejected);

      // then
      assertThat(actual).isEqualTo(new VenueOrderRequested(SOME_EXCHANGE_ID, THIRD_ORDER_REFERENCE,
        SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldRequestTheNextSellBackForWhatAnUnfilledOneLeft() {
      // given
      var unfilled = sellBackSettledExchange(UNFILLED_SELL_BACK);

      // when
      var actual = retryEvent(unfilled);

      // then
      assertThat(actual).isEqualTo(new VenueOrderRequested(SOME_EXCHANGE_ID, THIRD_ORDER_REFERENCE,
        SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldRequestTheNextSellBackForTheRemainderOfAPartFill() {
      // given
      var partFilled = sellBackPosted(sellBackPostingExchange(PART_FILLED_SELL_BACK), PostingOutcome.POSTED)
        .getLast().exchange();

      // when
      var actual = retryEvent(partFilled);

      // then
      assertThat(actual).isEqualTo(new VenueOrderRequested(SOME_EXCHANGE_ID, THIRD_ORDER_REFERENCE,
        SOME_SELL_BACK_REMAINDER, Asset.BTC));
    }

    private static Object retryEvent(Exchange stopped) {
      var ordered = stopped.orderRecovery(new RecoveryOrder("retry-sell-back", RecoveryAction.RETRY, "retry"),
        SOME_SWEEP_CLOCK).exchange();
      return apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).getFirst().event();
    }
  }

  @Nested
  class WhenPostingTheSellBack {

    @Test
    void shouldPostTheSellBackWithTheForwardVenueFeesWithheldFromTheGuest() {
      // given
      var settled = sellBackSettledExchange(SHORT_SELL_BACK);
      var expected = new ExchangeChangeResult(withStages(settled, Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED),
        new SellBackPostingRequested(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE, 2, SOME_SELL_BACK_AMOUNT,
          btc("0.49"), btc("0.0005"), eth("0"), SOME_PAYOUT_VENUE_FEES));

      // when
      var actual = settled.requestSellBackPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldWithholdTheForwardVenueFeesOnlyOnTheFirstSellBackPosted() {
      // given
      var partFilled = sellBackPosted(sellBackPostingExchange(PART_FILLED_SELL_BACK), PostingOutcome.POSTED)
        .getLast().exchange();
      var retried = retried(partFilled);
      var remainder = apply(retried, retried.sellBackResultSteps(REMAINDER_SELL_BACK, SOME_SWEEP_CLOCK)).getLast()
        .exchange();

      // when
      var actual = remainder.requestSellBackPosting(SOME_SWEEP_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new SellBackPostingRequested(SOME_EXCHANGE_ID, THIRD_ORDER_POSTING_REFERENCE, 3,
        SOME_SELL_BACK_REMAINDER, btc("0.19"), btc("0.0002"), eth("0"), eth("0")));
    }

    @Test
    void shouldRefuseToPostASellBackThatSoldNothing() {
      // given
      var unfilled = sellBackSettled(sellingBackExchange(), UNFILLED_SELL_BACK).getFirst().exchange();

      // when / then
      assertThatThrownBy(() -> unfilled.requestSellBackPosting(SOME_SWEEP_CLOCK))
        .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldStopForTheRemainderOnceAPartFillIsPosted() {
      // given
      var posting = sellBackPostingExchange(PART_FILLED_SELL_BACK);
      var posted = withStages(posting, Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED);
      var expected = List.of(new ExchangeChangeResult(posted, null), new ExchangeChangeResult(withStages(posted,
        Exchange.Stage.VENUE_SELL_BACK_FAILED), null));

      // when
      var actual = sellBackPosted(posting, PostingOutcome.POSTED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStopARefusedSellBackPosting() {
      // given
      var posting = sellBackPostingExchange(SHORT_SELL_BACK);
      var refused = withStages(posting.toBuilder().refusedPostings(List.of(SECOND_ORDER_POSTING_REFERENCE)).build(),
        Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED);

      // when
      var actual = sellBackPosted(posting, PostingOutcome.REFUSED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(new ExchangeChangeResult(refused, null)));
    }

    @Test
    void shouldPostARefusedSellBackUnderTheSecondReferenceOnARetry() {
      // given
      var refused = sellBackPosted(sellBackPostingExchange(SHORT_SELL_BACK), PostingOutcome.REFUSED).getLast()
        .exchange();

      // when
      var actual = retried(refused).sellBackPostingReference();

      // then
      assertThat(actual).isEqualTo(SECOND_ORDER_POSTING_REFERENCE + ":2");
    }

    @Test
    void shouldApplyALatePostingAfterARefusal() {
      // given
      var refused = sellBackPosted(sellBackPostingExchange(SHORT_SELL_BACK), PostingOutcome.REFUSED).getLast()
        .exchange();

      // when
      var actual = sellBackPosted(refused, PostingOutcome.POSTED).getLast().exchange().getCurrentState();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED);
    }
  }

  @Nested
  class WhenSettlingTheYield {

    @Test
    void shouldWriteOffAShortfall() {
      // given
      var posted = sellBackPostedExchange(SHORT_SELL_BACK);
      var expected = new ExchangeChangeResult(withStages(posted, Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED),
        new WriteOffDue(SOME_EXCHANGE_ID, new RecordWriteOff(shortfallOrigin(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
          null, SOME_SHORTFALL, LedgerAccount.OWED_TO_GUESTS, SHORTFALL_REASON)));

      // when
      var actual = soldBackSettled(posted);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(expected));
    }

    @Test
    void shouldPostASurplusToMargin() {
      // given
      var posted = sellBackPostedExchange(SURPLUS_SELL_BACK);
      var expected = new ExchangeChangeResult(withStages(posted,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED),
        new VenueReturnSurplusPostingRequested(
          SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID), SOME_SURPLUS));

      // when
      var actual = soldBackSettled(posted);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(expected));
    }

    @Test
    void shouldSettleNothingWhenTheYieldMatchesTheSweep() {
      // when
      var actual = sellBackPostedExchange(EVEN_SELL_BACK).sellBackSettlementSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldGoStraightOnToTheReturnWhenTheYieldMatchesTheSweep() {
      // when
      var actual = sellBackPostedExchange(EVEN_SELL_BACK).awaitsVenueReturnRequest();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldCountTheSellBacksProceedsBeforeTheirFees() {
      // when
      var actual = sellBackPostedExchange(SHORT_SELL_BACK).sellBackYield();

      // then
      assertThat(actual).isEqualTo(btc("0.49"));
    }

    @Test
    void shouldCountTheUnsoldSendAssetOfAPartConversionInTheYield() {
      // when
      var actual = partSellBackPostedExchange().sellBackYield();

      // then
      assertThat(actual).isEqualTo(btc("0.48"));
    }

    @Test
    void shouldWriteOffAPartConversionsShortfallWithItsForwardLeftover() {
      // given
      var posted = partSellBackPostedExchange();
      var expected = new ExchangeChangeResult(withStages(posted, Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED),
        new WriteOffDue(SOME_EXCHANGE_ID, new RecordWriteOff(shortfallOrigin(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID,
          null, PART_SHORTFALL, LedgerAccount.OWED_TO_GUESTS, SHORTFALL_REASON)));

      // when
      var actual = soldBackSettled(posted);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(expected));
    }

    @Test
    void shouldNotSettleBeforeTheRemainderIsSoldBack() {
      // given
      var partFilled = sellBackPosted(sellBackPostingExchange(PART_FILLED_SELL_BACK), PostingOutcome.POSTED)
        .getLast().exchange();

      // when
      var actual = partFilled.sellBackSettlementSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldGoOnToTheReturnOnceTheShortfallIsPosted() {
      // when
      var actual = shortfallSettledExchange(true);

      // then
      assertThat(List.of(actual.getCurrentState(), actual.awaitsVenueReturnRequest())).containsExactly(
        Exchange.Stage.VENUE_RETURN_SHORTFALL_COMPLETED, true);
    }

    @Test
    void shouldStopWhenTheShortfallIsRejected() {
      // given
      var pending = shortfallPendingExchange();
      var rejected = withStages(pending, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED);

      // when
      var actual = apply(pending, pending.shortfallResultSteps(shortfallOrigin(SOME_EXCHANGE_ID), false,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(new ExchangeChangeResult(rejected, null)));
    }

    @Test
    void shouldIgnoreTheResultOfAnotherWriteOff() {
      // when
      var actual = shortfallPendingExchange().shortfallResultSteps("another-origin", true, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRecordTheShortfallAgainUnderANumberedOriginOnARetry() {
      // given
      var ordered = shortfallSettledExchange(false).orderRecovery(new RecoveryOrder("retry-shortfall",
        RecoveryAction.RETRY, "retry"), SOME_SWEEP_CLOCK).exchange();

      // when
      var actual = apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).getFirst().event();

      // then
      assertThat(actual).isEqualTo(new WriteOffDue(SOME_EXCHANGE_ID, new RecordWriteOff(shortfallOrigin(
        SOME_EXCHANGE_ID) + ":2", SOME_EXCHANGE_ID, null, SOME_SHORTFALL, LedgerAccount.OWED_TO_GUESTS,
        SHORTFALL_REASON)));
    }

    @Test
    void shouldScreenTheRefundAddressOnceTheShortfallIsPosted() {
      // given
      var settled = shortfallSettledExchange(true);

      // when
      var actual = apply(settled, settled.venueReturnScreeningSteps(SOME_SWEEP_CLOCK)).getLast().exchange();

      // then
      assertThat(List.of(actual.getCurrentState(), actual.status())).containsExactly(
        Exchange.Stage.REFUND_SCREENING_TRIGGERED, Exchange.Status.REFUND_PENDING);
    }

    @Test
    void shouldGoOnToTheReturnOnceTheSurplusIsPosted() {
      // when
      var actual = surplusPostedExchange();

      // then
      assertThat(List.of(actual.getCurrentState(), actual.awaitsVenueReturnRequest())).containsExactly(
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED, true);
    }

    @Test
    void shouldStopARefusedSurplusPosting() {
      // given
      var posting = surplusPostingExchange();
      var refused = withStages(posting.toBuilder().refusedPostings(List.of(surplusPostingReference(SOME_EXCHANGE_ID)))
        .build(), Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED);

      // when
      var actual = apply(posting, posting.surplusPostingSteps(surplusPostingReference(SOME_EXCHANGE_ID),
        PostingOutcome.REFUSED, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(new ExchangeChangeResult(refused, null)));
    }

    @Test
    void shouldPostARefusedSurplusUnderTheSecondReferenceOnARetry() {
      // given
      var posting = surplusPostingExchange();
      var refused = apply(posting, posting.surplusPostingSteps(surplusPostingReference(SOME_EXCHANGE_ID),
        PostingOutcome.REFUSED, SOME_SWEEP_CLOCK)).getLast().exchange();

      // when
      var actual = retried(refused).surplusPostingReference();

      // then
      assertThat(actual).isEqualTo(surplusPostingReference(SOME_EXCHANGE_ID) + ":2");
    }

    @Test
    void shouldPostATimedOutSurplusAgainUnderTheSameReference() {
      // when
      var actual = retried(surplusPostingFailedExchange()).surplusPostingReference();

      // then
      assertThat(actual).isEqualTo(surplusPostingReference(SOME_EXCHANGE_ID));
    }
  }

  private static Exchange settledAs(Exchange selling, VenueOrderResult result) {
    var orders = new ArrayList<>(selling.venueOrders());
    orders.set(orders.size() - 1, orders.getLast().settled(result));
    return selling.toBuilder().venueOrders(List.copyOf(orders)).build();
  }

  private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, SOME_SWEEP_TIME));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }

  private static List<ExchangeChangeResult> apply(Exchange exchange,
    List<Function<Exchange, ExchangeChangeResult>> steps) {
    return new ExchangeStateUpdater().apply(exchange, steps);
  }
}
