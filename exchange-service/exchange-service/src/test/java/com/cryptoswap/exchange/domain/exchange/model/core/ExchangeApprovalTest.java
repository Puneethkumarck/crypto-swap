package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.AT_THRESHOLD_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.DRIFTED_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.OTHER_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_TIME;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_THRESHOLD;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIME;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_DEADLINE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.declinedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.timedOutApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

// The fixtures' screened Exchange was created to send 0.5 BTC for an Estimate of 9.93905 ETH and received 0.5 BTC.
// The threshold is 0.02, so a fresh Estimate below 9.740269 ETH has drifted (#32).
class ExchangeApprovalTest {

  @Nested
  class DriftTests {

    @ParameterizedTest
    @CsvSource({"9.7, true", "9.740268, true", "9.740269, false", "9.8, false", "9.93905, false", "10.5, false"})
    void shouldDriftOnlyBeyondTheThreshold(String freshReceive, boolean expected) {
      // when
      var actual = screenedExchange().hasDrifted(cryptoAmount(freshReceive, Asset.ETH), SOME_APPROVAL_THRESHOLD);

      // then
      assertThat(actual).isEqualTo(expected);
    }

    // 0.45 BTC received of the 0.5 entered: 9.93905 x 0.45 / 0.5 = 8.945145 ETH expected, 8.7662421 the lowest within.
    @ParameterizedTest
    @CsvSource({"8.766242, true", "8.7662421, false", "8.8, false"})
    void shouldScaleTheOriginalEstimateToTheAmountReceived(String freshReceive, boolean expected) {
      // given
      var exchange = receiving(cryptoAmount("0.45", Asset.BTC));

      // when
      var actual = exchange.hasDrifted(cryptoAmount(freshReceive, Asset.ETH), SOME_APPROVAL_THRESHOLD);

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldNotDriftExactlyAtTheThreshold() {
      // when
      var actual = screenedExchange().hasDrifted(AT_THRESHOLD_RECEIVE, SOME_APPROVAL_THRESHOLD);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseAFreshEstimateInAnotherAsset() {
      // given
      var exchange = screenedExchange();
      var inBtc = cryptoAmount("9.7", Asset.BTC);

      // when / then
      assertThatThrownBy(() -> exchange.hasDrifted(inBtc, SOME_APPROVAL_THRESHOLD))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A fresh Estimate of BTC to ETH is in ETH, got 9.7 BTC");
    }
  }

  @Nested
  class WhenAwaitingApproval {

    @Test
    void shouldMoveToAwaitingApprovalWithTheFreshEstimateAndTheDeadline() {
      // given
      var screened = screenedExchange();
      var awaiting = withStage(screened.toBuilder()
        .approval(new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, null, null, null))
        .build(), Exchange.Stage.AWAITING_APPROVAL, SOME_APPROVAL_TIME);
      var expected = new ExchangeChangeResult(awaiting,
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.AWAITING_APPROVAL, SOME_APPROVAL_TIME));

      // when
      var actual = screened.awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, SOME_APPROVAL_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldWaitForAnAnswerBeforeTheDeadline() {
      // when
      var actual = awaitingApprovalExchange().awaitsApproval(SOME_ANSWER_CLOCK);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotWaitForAnAnswerFromTheDeadlineOn() {
      // when
      var actual = awaitingApprovalExchange().awaitsApproval(SOME_DEADLINE_CLOCK);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotWaitForASecondAnswer() {
      // when
      var actual = approvedExchange().awaitsApproval(SOME_ANSWER_CLOCK);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotWaitForAnAnswerOutsideAwaitingApproval() {
      // when
      var actual = screenedExchange().awaitsApproval(SOME_ANSWER_CLOCK);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotBeDelayed() {
      // when
      var actual = awaitingApprovalExchange().isDelayed();

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class WhenAnswered {

    @ParameterizedTest
    @CsvSource({"APPROVED", "DECLINED"})
    void shouldRecordTheAnswerWithItsKeyAndTellTheWorkflow(ApprovalAnswer answer) {
      // given
      var awaiting = awaitingApprovalExchange();
      var expected = new ExchangeChangeResult(awaiting.toBuilder()
        .approval(new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, answer, SOME_APPROVAL_KEY, SOME_ANSWER_TIME))
        .build(), new ApprovalAnswered(SOME_EXCHANGE_ID));

      // when
      var actual = awaiting.answerApproval(answer, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseAnAnswerOnceAnswered() {
      // given
      var approved = approvedExchange();

      // when / then
      assertThatThrownBy(() -> approved.answerApproval(ApprovalAnswer.DECLINED, OTHER_APPROVAL_KEY,
        SOME_ANSWER_CLOCK))
        .isInstanceOf(ApprovalNotWantedException.class)
        .hasMessage("Exchange %s waits for no answer to a new Estimate".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseAnAnswerFromTheDeadlineOn() {
      // given
      var awaiting = awaitingApprovalExchange();

      // when / then
      assertThatThrownBy(() -> awaiting.answerApproval(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY,
        SOME_DEADLINE_CLOCK))
        .isInstanceOf(ApprovalNotWantedException.class)
        .hasMessage("Exchange %s waits for no answer to a new Estimate".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseAnAnswerOutsideAwaitingApproval() {
      // given
      var screened = screenedExchange();

      // when / then
      assertThatThrownBy(() -> screened.answerApproval(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK))
        .isInstanceOf(ApprovalNotWantedException.class)
        .hasMessage("Exchange %s waits for no answer to a new Estimate".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseTimedOutAsAGuestsAnswer() {
      // given
      var awaiting = awaitingApprovalExchange();

      // when / then
      assertThatThrownBy(() -> awaiting.answerApproval(ApprovalAnswer.TIMED_OUT, SOME_APPROVAL_KEY,
        SOME_ANSWER_CLOCK))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A Guest answers APPROVED or DECLINED, got TIMED_OUT");
    }

    @Test
    void shouldKnowTheSameAnswerWithTheSameKey() {
      // when
      var actual = approvedExchange().approvalAnsweredWith(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotKnowAnotherKey() {
      // when
      var actual = approvedExchange().approvalAnsweredWith(ApprovalAnswer.APPROVED, OTHER_APPROVAL_KEY);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotKnowAKeyBeforeAnyAnswer() {
      // when
      var actual = awaitingApprovalExchange().approvalAnsweredWith(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseTheSameKeyWithTheOtherAnswer() {
      // given
      var approved = approvedExchange();

      // when / then
      assertThatThrownBy(() -> approved.approvalAnsweredWith(ApprovalAnswer.DECLINED, SOME_APPROVAL_KEY))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(SOME_APPROVAL_KEY));
    }
  }

  @Nested
  class WhenClosed {

    @Test
    void shouldRecordThatTheTimeRanOutWithNoAnswer() {
      // given
      var awaiting = awaitingApprovalExchange();
      var expected = new ExchangeChangeResult(awaiting.toBuilder()
        .approval(new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.TIMED_OUT, null,
          SOME_APPROVAL_DEADLINE))
        .build(), null);

      // when
      var actual = awaiting.closeApproval(SOME_DEADLINE_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepAnAnswerGivenBeforeTheTimer() {
      // given
      var declined = declinedExchange();
      var expected = new ExchangeChangeResult(declined, null);

      // when
      var actual = declined.closeApproval(SOME_DEADLINE_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepATimeoutAlreadyRecorded() {
      // given
      var timedOut = timedOutApprovalExchange();
      var expected = new ExchangeChangeResult(timedOut, null);

      // when
      var actual = timedOut.closeApproval(SOME_DEADLINE_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToCloseAnApprovalNeverAwaited() {
      // given
      var screened = screenedExchange();

      // when / then
      assertThatThrownBy(() -> screened.closeApproval(SOME_DEADLINE_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s never waited for an answer".formatted(SOME_EXCHANGE_ID));
    }
  }

  @Nested
  class WhenApproved {

    @Test
    void shouldSweepTheAmountReceivedFromAwaitingApproval() {
      // given
      var approved = approvedExchange();
      var sweeping = withStage(approved, Exchange.Stage.SWEEP_TRIGGERED, SOME_SWEEP_TIME);
      var reference = SOME_EXCHANGE_ID + ":SWEEP_TRIGGERED";
      var received = Objects.requireNonNull(approved.deposit()).amount();
      var expected = List.of(
        new ExchangeChangeResult(sweeping,
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.EXCHANGING, SOME_SWEEP_TIME)),
        new ExchangeChangeResult(sweeping.toBuilder()
          .sweep(SweepTransfer.requested(reference, received, SOME_FUNDING_ADDRESS)).build(),
          new SweepRequested(SOME_EXCHANGE_ID, reference, received, SOME_FUNDING_ADDRESS)));

      // when
      var actual = new ExchangeStateUpdater().apply(approved, approved.sweepSteps(SOME_FUNDING_ADDRESS,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStopForAnOperatorWhenTheSweepCannotBeRequested() {
      // given
      var approved = approvedExchange();
      var expected = new ExchangeChangeResult(withStage(approved, Exchange.Stage.SWEEP_FAILED, SOME_SWEEP_TIME),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.EXCHANGING, SOME_SWEEP_TIME));

      // when
      var actual = approved.failSweepRequest(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
  }

  private static Exchange withStage(Exchange exchange, Exchange.Stage stage, Instant at) {
    var history = new ArrayList<>(exchange.stageHistory());
    history.add(StageHistory.newStage(stage, at));
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }

  // The fixtures' screened Exchange as if its confirmed deposit had brought the amount given.
  private static Exchange receiving(CryptoAmount amount) {
    var screened = screenedExchange();
    var deposit = Objects.requireNonNull(screened.deposit());
    return screened.toBuilder().deposit(new Deposit(deposit.transferId(), deposit.transactionHash(), amount,
      deposit.confirmations(), deposit.requiredConfirmations())).build();
  }
}
