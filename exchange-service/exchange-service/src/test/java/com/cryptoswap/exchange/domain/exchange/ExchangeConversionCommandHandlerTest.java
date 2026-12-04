package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_CAP;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderRequested;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderSettled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

// The handler's conversion of an Exchange's swept amount with Venue Orders (#26): each step idempotent on the order's
// number, so the Workflow's Activities can run it again.
@ExtendWith(MockitoExtension.class)
class ExchangeConversionCommandHandlerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = handlerWithCap(SOME_VENUE_ORDER_CAP);
  }

  @Nested
  class WhenRequestingAnOrder {

    @Test
    void shouldSaveTheFirstOrderAndPublishItsRequest() {
      // given
      var posted = sweepPostedExchange();
      var change = venueOrderRequested(posted, 1).getFirst();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestVenueOrder(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var posted = sweepPostedExchange();
      var change = venueOrderRequested(posted, 1).getFirst();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 1);

      // then
      assertThat(actual).isEqualTo(new ResultWait(FIRST_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
    }

    @Test
    void shouldSaveTheSecondOrderOnceAndAnswerTheSameWaitWhenRunAgain() {
      // given
      var posted = firstOrderPostedExchange();
      var change = venueOrderRequested(posted, 2).getFirst();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());
      var first = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

      // when
      var again = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

      // then
      assertThat(again).isEqualTo(first).isEqualTo(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopTheExchangeForAnOperatorPastTheCap(CapturedOutput output) {
      // given
      handler = handlerWithCap(new VenueOrderCap(1));
      var posted = firstOrderPostedExchange();
      var change = posted.stopAtVenueOrderCap(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

      // then
      assertThat(actual).isNull();
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Venue Order cap reached, the Exchange waits for an "
        + "operator exchangeId=" + SOME_EXCHANGE_ID + " cap=1 tradableRemainder=0.19 BTC");
    }

    @Test
    void shouldWriteNothingWhenTheCapStopIsRunAgain() {
      // given
      handler = handlerWithCap(new VenueOrderCap(1));
      var stopped = firstOrderPostedExchange().stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));

      // when
      var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

      // then
      assertThat(actual).isNull();
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnOrderOutOfTurn() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(
        firstOrderSettledExchange(PART_FILLED_ORDER)));

      // when / then
      assertThatThrownBy(() -> handler.requestVenueOrder(SOME_EXCHANGE_ID, 2))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s cannot request Venue Order 2 in VENUE_ORDER_COMPLETED".formatted(SOME_EXCHANGE_ID));
    }
  }

  @Nested
  class WhenApplyingAnOrderResult {

    @Test
    void shouldSaveTheCompletedOrderAndSayWhatFollows() {
      // given
      var ordering = firstOrderingExchange();
      var change = venueOrderSettled(ordering, 1, PART_FILLED_ORDER).getFirst();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, PART_FILLED_ORDER);

      // then
      assertThat(actual).isEqualTo(ConversionStep.POST_THEN_REPRICE);
      then(exchanges).should().save(change.exchange());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedOrderAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var ordering = firstOrderingExchange();
      var change = venueOrderSettled(ordering, 1, FAILED_ORDER).getFirst();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, FAILED_ORDER);

      // then
      assertThat(actual).isEqualTo(ConversionStep.STOP);
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Venue Order failed, the Exchange waits for an operator "
        + "exchangeId=" + SOME_EXCHANGE_ID + " number=1");
    }

    @Test
    void shouldWriteNothingAndSayTheSameWhenTheSecondResultIsAppliedAgain() {
      // given
      var settled = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(settled));

      // when
      var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 2, FILLED_SECOND_ORDER);

      // then
      assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAResultOfAnOrderNotRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderingExchange()));

      // when / then
      assertThatThrownBy(() -> handler.applyVenueOrder(SOME_EXCHANGE_ID, 2, FILLED_SECOND_ORDER))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no Venue Order 2".formatted(SOME_EXCHANGE_ID));
    }
  }

  @Nested
  class WhenAnOrderTimesOut {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedStepAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var ordering = firstOrderingExchange();
      var change = ordering.failVenueOrder(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Venue Order timed out, the Exchange waits for an operator "
        + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_REFERENCE);
    }

    @Test
    void shouldSaveTheSecondOrdersTimeoutOnceWhenRunAgain() {
      // given
      var ordering = secondOrderingExchange();
      var change = ordering.failVenueOrder(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());
      handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 2);

      // when
      handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 2);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldWriteNothingOnceTimedOut() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderTimedOutExchange()));

      // when
      handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingForAnEarlierOrder() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(secondOrderingExchange()));

      // when
      handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRequestingAnOrdersPosting {

    @Test
    void shouldSaveTheExchangeAndPublishThePosting() {
      // given
      var completed = firstOrderSettledExchange(PART_FILLED_ORDER);
      var change = completed.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(completed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 1);

      // then
      assertThat(actual).isEqualTo(new ResultWait(FIRST_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldWriteNothingAndAnswerTheSameWaitForTheSecondOrderRequestedAgain() {
      // given
      var completed = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting(completed, 2)));

      // when
      var actual = handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 2);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingAnOrdersPostingResult {

    @Test
    void shouldSaveTheCompletedPostingWhenPosted() {
      // given
      var posting = firstOrderPostingExchange();
      var change = posting.venueOrderPostingSteps(1, PostingOutcome.POSTED, SOME_SWEEP_CLOCK).getFirst()
        .apply(posting);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaitedWhenRefused(CapturedOutput output) {
      // given
      var posting = firstOrderPostingExchange();
      var change = posting.failVenueOrderPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Venue Order Posting refused, the Exchange waits for an "
        + "operator exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_POSTING_REFERENCE);
    }

    @Test
    void shouldSaveTheSecondOrdersPostingOnceWhenRunAgain() {
      // given
      var posting = posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2);
      var change = posting.venueOrderPostingSteps(2, PostingOutcome.POSTED, SOME_SWEEP_CLOCK).getFirst()
        .apply(posting);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());
      handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 2, PostingOutcome.POSTED);

      // when
      handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 2, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldWriteNothingWhenTheResultWasAlreadyApplied(PostingOutcome outcome) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderPostedExchange()));

      // when
      handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, outcome);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenAnOrdersPostingTimesOut {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var posting = firstOrderPostingExchange();
      var change = posting.failVenueOrderPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Venue Order Posting timed out, the Exchange waits for an "
        + "operator exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_POSTING_REFERENCE);
    }

    @Test
    void shouldSaveTheSecondOrdersPostingTimeoutOnceWhenRunAgain() {
      // given
      var posting = posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2);
      var change = posting.failVenueOrderPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());
      handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 2);

      // when
      handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 2);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldWriteNothingOnceRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderPostedExchange()));

      // when
      handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  private ExchangeCommandHandler handlerWithCap(VenueOrderCap cap) {
    return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
      REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
      new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
      new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), cap, new ExchangeStateUpdater(), SOME_SWEEP_CLOCK);
  }
}
