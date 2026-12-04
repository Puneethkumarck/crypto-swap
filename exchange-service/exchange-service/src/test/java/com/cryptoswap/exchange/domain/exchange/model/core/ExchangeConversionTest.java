package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.UNFILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderRequested;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderSettled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

// The Exchange converting its swept amount with Venue Orders (#26): each order and its Posting, numbered from 1.
class ExchangeConversionTest {

  @Nested
  class WhenRequestingAnOrder {

    @Test
    void shouldRecordTheFirstOrderOfTheSweptAmountAndRequestIt() {
      // given
      var posted = sweepPostedExchange();
      var order = VenueOrder.requested(1, FIRST_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH);
      var expected = List.of(new ExchangeChangeResult(withStages(withOrders(posted, order),
        Exchange.Stage.VENUE_ORDER_TRIGGERED),
        new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH)));

      // when
      var actual = venueOrderRequested(posted, 1);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordTheNextOrderOfTheTradableRemainderOnceThePostingIsRecorded() {
      // given
      var posted = firstOrderPostedExchange();
      var second = VenueOrder.requested(2, SECOND_ORDER_REFERENCE, btc("0.19"), Asset.ETH);
      var expected = List.of(new ExchangeChangeResult(withStages(withOrders(posted, posted.venueOrders().getFirst(),
        second), Exchange.Stage.VENUE_ORDER_TRIGGERED),
        new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE, btc("0.19"), Asset.ETH)));

      // when
      var actual = venueOrderRequested(posted, 2);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestTheNextOrderAtOnceWhenAnOrderHadNothingToRecord() {
      // given
      var unfilled = firstOrderSettledExchange(UNFILLED_ORDER);

      // when
      var actual = ordering(unfilled, 2).lastVenueOrder();

      // then
      assertThat(actual).isEqualTo(VenueOrder.requested(2, SECOND_ORDER_REFERENCE, btc("0.5"), Asset.ETH));
    }

    static Stream<Arguments> ordersOutOfTurn() {
      return Stream.of(
        Arguments.of("a second order before the first", (Supplier<Exchange>) () -> sweepPostedExchange(), 2),
        Arguments.of("a first order again", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1),
        Arguments.of("before the Posting is recorded",
          (Supplier<Exchange>) () -> firstOrderSettledExchange(PART_FILLED_ORDER), 2),
        Arguments.of("after a filled order", (Supplier<Exchange>) () -> firstOrderSettledExchange(FILLED_ORDER), 2),
        Arguments.of("after a failed order", (Supplier<Exchange>) () -> firstOrderSettledExchange(FAILED_ORDER), 2),
        Arguments.of("a third order after the first", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 3));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ordersOutOfTurn")
    void shouldRefuseAnOrderOutOfTurn(String name, Supplier<Exchange> exchange, int number) {
      // given
      var current = exchange.get();

      // when / then
      assertThatThrownBy(() -> current.venueOrderSteps(number, SOME_SWEEP_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s cannot request Venue Order %d in %s".formatted(SOME_EXCHANGE_ID, number,
          current.getCurrentState()));
    }

    @Test
    void shouldStopAtTheCapWithNothingRequested() {
      // given
      var posted = firstOrderPostedExchange();
      var expected = new ExchangeChangeResult(withStages(posted, Exchange.Stage.VENUE_ORDER_FAILED), null);

      // when
      var actual = posted.stopAtVenueOrderCap(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
  }

  @Nested
  class WhenAnOrderSettles {

    @Test
    void shouldRecordACompletedOrderAndCompleteTheStep() {
      // given
      var ordering = firstOrderingExchange();
      var completed = ordering.venueOrders().getFirst().settled(PART_FILLED_ORDER);
      var expected = List.of(new ExchangeChangeResult(withStages(withOrders(ordering, completed),
        Exchange.Stage.VENUE_ORDER_COMPLETED), null));

      // when
      var actual = venueOrderSettled(ordering, 1, PART_FILLED_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldApplyACompletedResultThatCameAfterTheTimeout() {
      // given
      var timedOut = firstOrderTimedOutExchange();
      var completed = timedOut.venueOrders().getFirst().settled(FILLED_ORDER);
      var expected = List.of(new ExchangeChangeResult(withStages(withOrders(timedOut, completed),
        Exchange.Stage.VENUE_ORDER_COMPLETED), null));

      // when
      var actual = venueOrderSettled(timedOut, 1, FILLED_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheStepForAFailedOrder() {
      // given
      var ordering = firstOrderingExchange();
      var failed = ordering.venueOrders().getFirst().settled(FAILED_ORDER);
      var expected = List.of(new ExchangeChangeResult(withStages(withOrders(ordering, failed),
        Exchange.Stage.VENUE_ORDER_FAILED), null));

      // when
      var actual = venueOrderSettled(ordering, 1, FAILED_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOnlyRecordAFailedResultThatCameAfterTheTimeout() {
      // given
      var timedOut = firstOrderTimedOutExchange();
      var failed = timedOut.venueOrders().getFirst().settled(FAILED_ORDER);
      var expected = List.of(new ExchangeChangeResult(withOrders(timedOut, failed), null));

      // when
      var actual = venueOrderSettled(timedOut, 1, FAILED_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordTheSecondOrderBesideTheFirst() {
      // given
      var ordering = secondOrderingExchange();

      // when
      var actual = settled(ordering, 2, FILLED_SECOND_ORDER).venueOrders();

      // then
      assertThat(actual).isEqualTo(List.of(ordering.venueOrders().getFirst(),
        ordering.venueOrders().getLast().settled(FILLED_SECOND_ORDER)));
    }

    static Stream<Arguments> resultsThatChangeNothing() {
      return Stream.of(
        Arguments.of("a result applied again", (Supplier<Exchange>) () -> firstOrderSettledExchange(FILLED_ORDER), 1),
        Arguments.of("a result of an earlier order", (Supplier<Exchange>) () -> secondOrderingExchange(), 1),
        Arguments.of("a result of an order not requested", (Supplier<Exchange>) () -> firstOrderingExchange(), 2),
        Arguments.of("a result before any order", (Supplier<Exchange>) () -> sweepPostedExchange(), 1));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("resultsThatChangeNothing")
    void shouldTakeNoStepForAResultItDoesNotWaitFor(String name, Supplier<Exchange> exchange, int number) {
      // when
      var actual = exchange.get().venueOrderResultSteps(number, FILLED_ORDER, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldFailTheStepWhenNoResultCameInTime() {
      // given
      var ordering = firstOrderingExchange();
      var expected = new ExchangeChangeResult(withStages(ordering, Exchange.Stage.VENUE_ORDER_FAILED), null);

      // when
      var actual = ordering.failVenueOrder(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
  }

  @Nested
  class WhenPostingAnOrder {

    @Test
    void shouldRequestTheFillAndLeftoverOfTheOrder() {
      // given
      var completed = firstOrderSettledExchange(PART_FILLED_ORDER);
      var expected = new ExchangeChangeResult(withStages(completed, Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
        new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0.3"), eth("4.8"),
          eth("0.0048"), btc("0.01")));

      // when
      var actual = completed.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseThePostingOfAnOrderWithNothingToRecord() {
      // given
      var unfilled = firstOrderSettledExchange(UNFILLED_ORDER);

      // when / then
      assertThatThrownBy(() -> unfilled.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no Venue Order 1 to record".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldCompleteTheStepWhenRecorded() {
      // given
      var posting = firstOrderPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting,
        Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED), null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.venueOrderPostingSteps(1, PostingOutcome.POSTED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldCompleteTheStepWhenRecordedAfterTheTimeout() {
      // given
      var failed = firstOrderPostingFailedExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(failed,
        Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED), null));

      // when
      var actual = new ExchangeStateUpdater().apply(failed, failed.venueOrderPostingSteps(1, PostingOutcome.POSTED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheStepWhenRefused() {
      // given
      var posting = firstOrderPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting, Exchange.Stage.VENUE_ORDER_POSTING_FAILED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.venueOrderPostingSteps(1,
        PostingOutcome.REFUSED, SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    static Stream<Arguments> postingResultsThatChangeNothing() {
      return Stream.of(
        Arguments.of("recorded again", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1,
          PostingOutcome.POSTED),
        Arguments.of("refused once failed", (Supplier<Exchange>) () -> firstOrderPostingFailedExchange(), 1,
          PostingOutcome.REFUSED),
        Arguments.of("of another order", (Supplier<Exchange>) () -> firstOrderPostingExchange(), 2,
          PostingOutcome.POSTED),
        Arguments.of("of an earlier order", (Supplier<Exchange>) () -> secondOrderingExchange(), 1,
          PostingOutcome.POSTED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("postingResultsThatChangeNothing")
    void shouldTakeNoStepForAPostingResultItDoesNotWaitFor(String name, Supplier<Exchange> exchange, int number,
      PostingOutcome outcome) {
      // when
      var actual = exchange.get().venueOrderPostingSteps(number, outcome, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    static Stream<Arguments> postingsRequested() {
      return Stream.of(
        Arguments.of("before it", (Supplier<Exchange>) () -> firstOrderSettledExchange(PART_FILLED_ORDER), 1, false),
        Arguments.of("while it waits", (Supplier<Exchange>) () -> firstOrderPostingExchange(), 1, true),
        Arguments.of("once failed", (Supplier<Exchange>) () -> firstOrderPostingFailedExchange(), 1, true),
        Arguments.of("once recorded", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1, true),
        Arguments.of("once the next order is requested", (Supplier<Exchange>) () -> secondOrderingExchange(), 1,
          true),
        Arguments.of("for an order not requested", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 2, false));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("postingsRequested")
    void shouldTellWhetherThePostingWasRequested(String name, Supplier<Exchange> exchange, int number,
      boolean requested) {
      // when
      var actual = exchange.get().hasRequestedVenueOrderPosting(number);

      // then
      assertThat(actual).isEqualTo(requested);
    }
  }

  @Test
  void shouldEnterTheSameFourStagesForARepricedOrder() {
    // given
    var completed = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
    var secondPosted = posted(posting(completed, 2), 2);
    var sweepStages = sweepPostedExchange().stageHistory().size();

    // when
    var actual = secondPosted.stageHistory().stream().skip(sweepStages).map(StageHistory::stage).toList();

    // then
    assertThat(actual).isEqualTo(List.of(Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_COMPLETED,
      Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED,
      Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_COMPLETED,
      Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED));
  }

  @Test
  void shouldGiveEachOrderAReferenceWithItsNumber() {
    // when
    var actual = sweepPostedExchange().referenceOf(Exchange.Stage.VENUE_ORDER_TRIGGERED, 12);

    // then
    assertThat(actual).isEqualTo(SOME_EXCHANGE_ID + ":VENUE_ORDER_TRIGGERED:12");
  }

  // The Exchange with exactly these Venue Orders.
  private static Exchange withOrders(Exchange exchange, VenueOrder... orders) {
    return exchange.toBuilder().venueOrders(List.of(orders)).build();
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
