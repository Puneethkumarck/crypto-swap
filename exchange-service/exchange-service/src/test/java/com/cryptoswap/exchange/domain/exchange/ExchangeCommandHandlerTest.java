package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.droppedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningFailedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCommandHandlerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @Nested
  class WhenCreating {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishItsCreation() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id")))
        .willAnswer(invocation -> invocation.getArgument(0));

      // when
      handler.create(NEW_EXCHANGE);

      // then
      then(exchanges).should().save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"));
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldPublishNothingWhenTheExchangeIsAlreadyRecorded() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      var duplicate = ExchangeAlreadyExistsException.of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"))).willThrow(duplicate);

      // when / then
      assertThatThrownBy(() -> handler.create(NEW_EXCHANGE))
        .isSameAs(duplicate);
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRecordingADeposit {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_DEPOSIT_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInConfirmingAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = depositSeen(created, seenDeposit(0), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0));

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSaveOnceAndPublishEachChangeInOrderWhenConfirmedAtFirstSight() {
      // given
      var created = createdExchange();
      var changes = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldReportTheDepositConfirmed() {
      // given
      var confirming = confirmingExchange();
      var change = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldWriteNothingWhenTheSameDepositIsRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(1));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillReportAConfirmedDepositWhenNothingChanges() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldWriteNothingForAnIrregularDeposit() {
      // given
      var wrongAsset = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAsset);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillReportWaitingForAnIrregularDeposit() {
      // given
      var wrongAsset = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, wrongAsset);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0)))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheConfirmingDepositIsRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

  }

  @Nested
  class WhenRequestingPosting {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_POSTING_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheDepositReceivedPosting() {
      // given
      var confirmed = confirmedExchange();
      var change = confirmed.requestPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should()
        .publish(new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var confirmed = confirmedExchange();
      var change = confirmed.requestPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
    }

    @Test
    void shouldStillSayWhatTheWorkflowWaitsForOnceRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      var actual = handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenThePostingWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToRequestThePostingBeforeTheDepositIsConfirmed() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when / then
      assertThatThrownBy(() -> handler.requestPosting(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_CONFIRMING to DEPOSIT_POSTING_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingThePostingResult {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_POSTING_CLOCK);
    }

    @Test
    void shouldSaveTheCompletedPostingWhenPosted() {
      // given
      var posting = postingExchange();
      var change = posted(posting, PostingOutcome.POSTED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaitedWhenRefused(CapturedOutput output) {
      // given
      var posting = postingExchange();
      var change = posted(posting, PostingOutcome.REFUSED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(change.exchange().getCurrentState()).isEqualTo(Exchange.Stage.DEPOSIT_POSTING_FAILED);
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit Posting refused, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldApplyAPostedResultThatArrivesAfterTheTimeout() {
      // given
      var failed = postingFailedExchange();
      var change = posted(failed, PostingOutcome.POSTED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldWriteNothingWhenTheResultWasAlreadyApplied(PostingOutcome outcome) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, outcome);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenThePostingTimesOut {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_POSTING_CLOCK);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var posting = postingExchange();
      var change = posting.failPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit Posting timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingWhenAResultWasAppliedFirst() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheFailureWasAlreadyRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingFailedExchange()));

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRequestingScreening {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_SCREENING_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheScreeningRequest() {
      // given
      var recorded = postedExchange();
      var change = recorded.requestScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(recorded));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var recorded = postedExchange();
      var change = recorded.requestScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(recorded));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenScreeningWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screeningExchange()));

      // when
      handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillSayWhatTheWorkflowWaitsForOnceRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      var actual = handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT));
    }

    @Test
    void shouldRefuseToRequestScreeningBeforeTheDepositIsRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingExchange()));

      // when / then
      assertThatThrownBy(() -> handler.requestScreening(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_POSTING_TRIGGERED to DEPOSIT_SCREENING_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingScreening {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_SCREENING_CLOCK);
    }

    @Test
    void shouldSaveOnceAndPublishVerifyingOnHold() {
      // given
      var screening = screeningExchange();
      var changes = screened(screening, ScreeningDecision.HOLD);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldSaveTheCompletedScreeningOnProceed() {
      // given
      var screening = screeningExchange();
      var change = screened(screening, ScreeningDecision.PROCEED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.PROCEED);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldApplyADecisionThatArrivesAfterTheTimeout() {
      // given
      var failed = screeningFailedExchange();
      var changes = screened(failed, ScreeningDecision.HOLD);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failed));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
    }

    @Test
    void shouldWriteNothingWhenTheDecisionWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenScreeningTimesOut {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_SCREENING_CLOCK);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedScreeningAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var screening = screeningExchange();
      var change = screening.failScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit screening timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"PROCEED", "HOLD"})
    void shouldWriteNothingWhenADecisionWasAppliedFirst(ScreeningDecision decision) {
      // given
      var decided = screened(screeningExchange(), decision).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(decided));

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheTimeoutWasAlreadyRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screeningFailedExchange()));

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenADepositIsDropped {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_DROP_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInWaitingAndPublishItsStatus() {
      // given
      var confirming = confirmingExchange();
      var change = confirming.returnToWaiting(SOME_DROP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    void shouldReportTheExchangeWaiting() {
      // given
      var confirming = confirmingExchange();
      var change = confirming.returnToWaiting(SOME_DROP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldWriteNothingWhenTheDropIsAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(droppedExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingForTheDropOfAnotherTransfer() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, OTHER_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMING);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWriteNothingAndAlertAnOperatorWhenTheDepositHasItsConfirmations(CapturedOutput output) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
      assertThat(output.getAll()).containsPattern("ERROR .*Deposit dropped after its confirmations, nothing changed, "
        + "the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID + " transferId=" + SOME_TRANSFER_ID);
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID))
        .isInstanceOf(ExchangeNotFoundException.class);
    }
  }

  @Nested
  class WhenExpiring {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new ExchangeStateUpdater(), SOME_EXPIRY_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInExpiredAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldAnswerWhenTheLateDepositWindowEnds() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillAnswerWhenTheLateDepositWindowEndsWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingOnceADepositIsRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.expire(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }
}
