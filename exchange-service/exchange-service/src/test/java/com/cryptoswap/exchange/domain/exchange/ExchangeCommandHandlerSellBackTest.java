package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.PART_FILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SURPLUS_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.UNFILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.convertedReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.payoutRefusedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackEntered;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPosted;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingFailedExchange;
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
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_CAP;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCommandHandlerSellBackTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
      REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
      new ScreeningTimeout(SOME_SCREENING_TIMEOUT), new SweepTimeout(SOME_SWEEP_TIMEOUT),
      new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
      SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
      SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY, SOME_MARGIN, new ExchangeStateUpdater(),
      SOME_SWEEP_CLOCK);
  }

  private static Exchange settledShortfall(Exchange pending, boolean posted) {
    return new ExchangeStateUpdater().apply(pending, pending.shortfallResultSteps(shortfallOrigin(SOME_EXCHANGE_ID),
      posted, SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  private void found(Exchange exchange) {
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
  }

  private void saves(Exchange exchange) {
    given(exchanges.save(exchange)).willReturn(exchange);
  }

  @Nested
  class WhenSellingBack {

    @Test
    void shouldRequestTheSellBackAndAnswerItsWait() {
      // given
      var ordered = sellBackOrderedExchange();
      found(ordered);
      saves(sellBackEntered(ordered).getLast().exchange());

      // when
      var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).contains(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      then(eventPublisher).should().publish(new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE,
        SOME_SELL_BACK_AMOUNT, Asset.BTC));
    }

    @Test
    void shouldWriteNothingWhenTheSellBackIsRequestedAgain() {
      // given
      found(sellingBackExchange());

      // when
      var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).contains(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWaitForAnAddressWithNoneOnFile(CapturedOutput output) {
      // given
      var ordered = ordered(payoutRefusedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      found(ordered);
      saves(sellBackEntered(ordered).getLast().exchange());

      // when
      var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEmpty();
      assertThat(output.getAll()).containsPattern("ERROR .*No Refund Address for the return of a converted deposit");
    }

    @Test
    void shouldWriteNothingWhileStillWaitingForAnAddress() {
      // given
      found(convertedReturnAddressMissingExchange());

      // when
      var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEmpty();
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyAFilledSellBackAndSayItPosts() {
      // given
      var selling = sellingBackExchange();
      found(selling);
      saves(sellBackSettled(selling, SHORT_SELL_BACK).getLast().exchange());

      // when
      var actual = handler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK);

      // then
      assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
    }

    @Test
    void shouldAnswerTheSameStepForAResultAppliedAgain() {
      // given
      found(sellBackSettledExchange(SHORT_SELL_BACK));

      // when
      var actual = handler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK);

      // then
      assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopASellBackThatSoldNothing(CapturedOutput output) {
      // given
      var selling = sellingBackExchange();
      found(selling);
      saves(sellBackSettled(selling, UNFILLED_SELL_BACK).getLast().exchange());

      // when
      var actual = handler.applySellBack(SOME_EXCHANGE_ID, UNFILLED_SELL_BACK);

      // then
      assertThat(actual.posts()).isFalse();
      assertThat(output.getAll()).containsPattern("ERROR .*Sell-back stopped, the Exchange waits for an operator");
    }

    @Test
    void shouldStopARejectedSellBack() {
      // given
      var selling = sellingBackExchange();
      found(selling);
      saves(sellBackSettled(selling, FAILED_ORDER).getLast().exchange());

      // when
      var actual = handler.applySellBack(SOME_EXCHANGE_ID, FAILED_ORDER);

      // then
      assertThat(actual).isEqualTo(ConversionStep.STOP);
    }

    @Test
    void shouldStopATimedOutSellBackOnce() {
      // given
      var selling = sellingBackExchange();
      found(selling);

      // when
      handler.sellBackTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(selling.failSellBack(SOME_SWEEP_CLOCK).exchange());
    }

    @Test
    void shouldWriteNothingForASecondTimeout() {
      // given
      found(sellBackTimedOutExchange());

      // when
      handler.sellBackTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
    }
  }

  @Nested
  class WhenPostingTheSellBack {

    @Test
    void shouldRequestThePostingOnce() {
      // given
      var settled = sellBackSettledExchange(SHORT_SELL_BACK);
      found(settled);

      // when
      var actual = handler.requestSellBackPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      then(exchanges).should().save(settled.requestSellBackPosting(SOME_SWEEP_CLOCK).exchange());
    }

    @Test
    void shouldWriteNothingWhenThePostingIsRequestedAgain() {
      // given
      found(sellBackPostingExchange(SHORT_SELL_BACK));

      // when
      var actual = handler.requestSellBackPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldSayTheDepositIsSoldBackOncePosted() {
      // given
      var posting = sellBackPostingExchange(SHORT_SELL_BACK);
      found(posting);
      saves(sellBackPosted(posting, PostingOutcome.POSTED).getLast().exchange());

      // when
      var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
        PostingOutcome.POSTED);

      // then
      assertThat(actual).isEqualTo(SellBackPostingEnd.SOLD_BACK);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSayARemainderIsLeftOnceAPartFillIsPosted(CapturedOutput output) {
      // given
      var posting = sellBackPostingExchange(PART_FILLED_SELL_BACK);
      found(posting);
      saves(sellBackPosted(posting, PostingOutcome.POSTED).getLast().exchange());

      // when
      var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
        PostingOutcome.POSTED);

      // then
      assertThat(actual).isEqualTo(SellBackPostingEnd.REMAINDER_LEFT);
      assertThat(output.getAll()).containsPattern("ERROR .*Sell-back left a tradable remainder");
    }

    @Test
    void shouldSayARefusedPostingStopsTheReturn() {
      // given
      var posting = sellBackPostingExchange(SHORT_SELL_BACK);
      found(posting);
      saves(sellBackPosted(posting, PostingOutcome.REFUSED).getLast().exchange());

      // when
      var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
        PostingOutcome.REFUSED);

      // then
      assertThat(actual).isEqualTo(SellBackPostingEnd.REFUSED);
    }

    @Test
    void shouldAnswerTheSameEndForAPostingAppliedAgain() {
      // given
      found(sellBackPostedExchange(SHORT_SELL_BACK));

      // when
      var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
        PostingOutcome.POSTED);

      // then
      assertThat(actual).isEqualTo(SellBackPostingEnd.SOLD_BACK);
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldStopATimedOutPostingOnce() {
      // given
      var posting = sellBackPostingExchange(SHORT_SELL_BACK);
      found(posting);

      // when
      handler.sellBackPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(posting.failSellBackPosting(SOME_SWEEP_CLOCK).exchange());
    }

    @Test
    void shouldWriteNothingForASecondPostingTimeout() {
      // given
      found(sellBackPostingFailedExchange());

      // when
      handler.sellBackPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
    }
  }

  @Nested
  class WhenSettlingTheYield {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWriteOffAShortfallAndWaitForIt(CapturedOutput output) {
      // given
      var posted = sellBackPostedExchange(SHORT_SELL_BACK);
      var settled = soldBackSettled(posted).getLast();
      found(posted);
      saves(settled.exchange());

      // when
      var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SellBackSettlement.shortfall(shortfallOrigin(SOME_EXCHANGE_ID)));
      then(eventPublisher).should().publish(settled.event());
      assertThat(output.getAll()).containsPattern("ERROR .*Converted deposit returned for less than it was swept");
    }

    @Test
    void shouldWaitForTheSameShortfallWhenSettledAgain() {
      // given
      found(shortfallPendingExchange());

      // when
      var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SellBackSettlement.shortfall(shortfallOrigin(SOME_EXCHANGE_ID)));
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldPostASurplusAndWaitForItsPosting() {
      // given
      var posted = sellBackPostedExchange(SURPLUS_SELL_BACK);
      found(posted);
      saves(soldBackSettled(posted).getLast().exchange());

      // when
      var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SellBackSettlement.surplus(new ResultWait(surplusPostingReference(
        SOME_EXCHANGE_ID), SOME_POSTING_TIMEOUT)));
    }

    @Test
    void shouldSettleNothingWhenTheYieldMatchesTheSweep() {
      // given
      found(shortfallSettledExchange(true));

      // when
      var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SellBackSettlement.none());
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldApplyAPostedShortfallOnce() {
      // given
      var pending = shortfallPendingExchange();
      found(pending);

      // when
      handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);

      // then
      then(exchanges).should().save(settledShortfall(pending, true));
    }

    @Test
    void shouldWriteNothingForAShortfallAppliedAgain() {
      // given
      found(shortfallSettledExchange(true));

      // when
      handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopOnARejectedShortfall(CapturedOutput output) {
      // given
      var pending = shortfallPendingExchange();
      found(pending);

      // when
      handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), false);

      // then
      then(exchanges).should().save(settledShortfall(pending, false));
      assertThat(output.getAll()).containsPattern("ERROR .*Shortfall write-off rejected");
    }

    @Test
    void shouldApplyAPostedSurplusOnce() {
      // given
      var posting = surplusPostingExchange();
      found(posting);

      // when
      handler.applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(new ExchangeStateUpdater().apply(posting, posting.surplusPostingSteps(
        surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast().exchange());
    }

    @Test
    void shouldWriteNothingForASurplusPostingAppliedAgain() {
      // given
      found(surplusPostedExchange());

      // when
      handler.applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldStopATimedOutSurplusPostingOnce() {
      // given
      var posting = surplusPostingExchange();
      found(posting);

      // when
      handler.surplusPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(posting.failSurplusPosting(SOME_SWEEP_CLOCK).exchange());
    }
  }

  @Nested
  class WhenRetrying {

    @Test
    void shouldRetryATimedOutSellBackUnderItsReference() {
      // given
      found(retryOrdered(sellBackTimedOutExchange()));
      given(exchanges.save(any())).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT),
        0));
    }

    @Test
    void shouldRetryARefusedSellBackPostingUnderItsSecondReference() {
      // given
      var refused = sellBackPosted(sellBackPostingExchange(SHORT_SELL_BACK), PostingOutcome.REFUSED).getLast()
        .exchange();
      found(retryOrdered(refused));
      given(exchanges.save(any())).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_ORDER_POSTING_REFERENCE + ":2",
        SOME_POSTING_TIMEOUT), 0));
    }

    @Test
    void shouldRecordARejectedShortfallAgainAndWaitForItWithNoTimeout() {
      // given
      found(retryOrdered(shortfallSettledExchange(false)));
      given(exchanges.save(any())).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(shortfallOrigin(SOME_EXCHANGE_ID) + ":2",
        Duration.ZERO), 0));
    }

    @Test
    void shouldPostATimedOutSurplusAgainUnderItsReference() {
      // given
      found(retryOrdered(surplusPostingFailedExchange()));
      given(exchanges.save(any())).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(surplusPostingReference(SOME_EXCHANGE_ID),
        SOME_POSTING_TIMEOUT), 0));
    }

    private static Exchange retryOrdered(Exchange stopped) {
      return stopped.orderRecovery(new RecoveryOrder("retry-converted-return", RecoveryAction.RETRY, "retry"),
        SOME_SWEEP_CLOCK).exchange();
    }
  }
}
