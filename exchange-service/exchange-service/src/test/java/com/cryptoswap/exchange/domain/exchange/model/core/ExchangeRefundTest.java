package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_UNAPPROVED_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.declinedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.declinedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundEntered;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.FAILED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.OTHER_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.operatorRefundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SECOND_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningDecided;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.retriedAt;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class ExchangeRefundTest {

  @Nested
  class WhenRequested {

    @Test
    void shouldMoveToFailedThenRecordTheRefundLessTheFeeAndRequestIt() {
      // given
      var screened = screenedExchange();
      var failed = withStages(screened.toBuilder().refundReason(SOME_REFUND_REASON).build(),
        Exchange.Stage.REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(failed, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_REFUND_TIME)),
        new ExchangeChangeResult(failed.toBuilder().refund(RefundTransfer.requested(SOME_REFUND_REFERENCE,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS)).build(),
          new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS)));

      // when
      var actual = refundEntered(screened);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSendATokenDepositWholeWithNoFeeEstimate() {
      // given
      var usdt = tokenExchange();
      var expected = withStages(usdt.toBuilder()
        .refundReason(SOME_REFUND_REASON)
        .refund(RefundTransfer.requested(SOME_REFUND_REFERENCE, cryptoAmount("50", Asset.USDT),
          cryptoAmount("0", Asset.USDT), SOME_REFUND_ADDRESS))
        .build(), Exchange.Stage.REFUND_TRIGGERED);

      // when
      var actual = new ExchangeStateUpdater().apply(usdt, usdt.refundSteps(SOME_REFUND_REASON, null,
        SOME_REFUND_CLOCK)).getLast().exchange();

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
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

    @ParameterizedTest
    @CsvSource({"REFUND_UNAVAILABLE, FAILED", "REFUND_ADDRESS_MISSING, REFUND_PENDING", "REFUND_FAILED, FAILED"})
    void shouldMoveWithTheReasonAndNoTransferWhenNothingIsSent(Exchange.Stage stage, Exchange.Status status) {
      // given
      var screened = screenedExchange();
      var expected = new ExchangeChangeResult(withStages(screened.toBuilder().refundReason(SOME_REFUND_REASON)
        .build(), stage), new ExchangeStatusChanged(SOME_EXCHANGE_ID, status, SOME_REFUND_TIME));

      // when
      var actual = stopWithNoTransfer(screened, stage);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"REFUND_UNAVAILABLE, false", "REFUND_ADDRESS_MISSING, false", "REFUND_FAILED, true"})
    void shouldWaitForAnOperatorOnlyWhenTheRefundCouldNotBeRequested(Exchange.Stage stage, boolean expected) {
      // when
      var actual = stopWithNoTransfer(screenedExchange(), stage).exchange().isDelayed();

      // then
      assertThat(actual).isEqualTo(expected);
    }

    private static ExchangeChangeResult stopWithNoTransfer(Exchange screened, Exchange.Stage stage) {
      return switch (stage) {
        case REFUND_UNAVAILABLE -> screened.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
        case REFUND_ADDRESS_MISSING -> screened.stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
        default -> screened.failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      };
    }
  }

  @Nested
  class WhenRefundPending {

    @Test
    void shouldAwaitARefundAddressWithNoneOnFile() {
      // when
      var actual = refundAddressMissingExchange().awaitsRefundAddress();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldAwaitNoRefundAddressOnceOneIsGiven() {
      // when
      var actual = refundAddressGivenExchange().awaitsRefundAddress();

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"DEPOSIT_SCREENING_COMPLETED", "REFUND_TRIGGERED",
      "REFUND_UNAVAILABLE", "REFUND_FAILED", "REFUND_COMPLETED"})
    void shouldAwaitNoRefundAddressInAnyOtherStage(Exchange.Stage stage) {
      // when
      var actual = inRefundStage(stage).awaitsRefundAddress();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldHaveDecidedTheRefundWhileARefundAddressIsWanted() {
      // when
      var actual = refundAddressMissingExchange().isRefundDecided();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldHaveTheRefundStillToRequestOnceARefundAddressIsGiven() {
      // when
      var actual = refundAddressGivenExchange().isRefundDecided();

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"DEPOSIT_SCREENING_COMPLETED, false", "REFUND_TRIGGERED, true", "REFUND_UNAVAILABLE, true",
      "REFUND_FAILED, true", "REFUND_COMPLETED, true"})
    void shouldHaveDecidedTheRefundOnceARefundStageIsEntered(Exchange.Stage stage, boolean expected) {
      // when
      var actual = inRefundStage(stage).isRefundDecided();

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldRecordTheRefundAddressGivenAndItsKeyWithNoStageChange() {
      // given
      var pending = refundAddressMissingExchange();
      var expected = new ExchangeChangeResult(pending.toBuilder().refundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build(), new RefundAddressGiven(SOME_EXCHANGE_ID));

      // when
      var actual = pending.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseARefundAddressOnceOneIsOnFile() {
      // when / then
      assertThatThrownBy(
        () -> refundAddressGivenExchange().giveRefundAddress(SOME_REFUND_ADDRESS, OTHER_REFUND_ADDRESS_KEY))
        .isInstanceOf(RefundAddressNotWantedException.class)
        .hasMessage("Exchange %s wants no Refund Address".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseARefundAddressOutsideRefundPending() {
      // when / then
      assertThatThrownBy(() -> refundingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY))
        .isInstanceOf(RefundAddressNotWantedException.class)
        .hasMessage("Exchange %s wants no Refund Address".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldKnowARetryOfTheRefundAddressGivenWithTheSameKey() {
      // when
      var actual = refundAddressGivenExchange().refundAddressGivenWith(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotTakeAnotherKeyForARetry() {
      // when
      var actual = refundAddressGivenExchange().refundAddressGivenWith(SOME_REFUND_ADDRESS, OTHER_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotTakeAnyKeyForARetryWhileNoRefundAddressWasGiven() {
      // when
      var actual = refundAddressMissingExchange().refundAddressGivenWith(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseTheKeyOfTheRefundAddressGivenWithAnotherAddress() {
      // when / then
      assertThatThrownBy(() -> refundAddressGivenExchange().refundAddressGivenWith(OTHER_REFUND_ADDRESS,
        SOME_REFUND_ADDRESS_KEY))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(
          SOME_REFUND_ADDRESS_KEY));
    }

    @Test
    void shouldMoveToFailedThenRequestTheRefundToTheAddressGiven() {
      // given
      var given = refundAddressGivenExchange();
      var failed = withStages(given, Exchange.Stage.REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(failed, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_REFUND_TIME)),
        new ExchangeChangeResult(failed.toBuilder().refund(RefundTransfer.requested(SOME_REFUND_REFERENCE,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS)).build(),
          new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS)));

      // when
      var actual = refundEntered(given);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveToFailedWithNothingToRefundOnceTheAddressIsGiven() {
      // given
      var given = refundAddressGivenExchange();
      var expected = new ExchangeChangeResult(withStages(given, Exchange.Stage.REFUND_UNAVAILABLE),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED, SOME_REFUND_TIME));

      // when
      var actual = given.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStopForAnOperatorWhenTheRefundCannotBeRequestedOnceTheAddressIsGiven() {
      // given
      var given = refundAddressGivenExchange();
      var expected = new ExchangeChangeResult(withStages(given, Exchange.Stage.REFUND_FAILED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED, SOME_REFUND_TIME));

      // when
      var actual = given.failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private static Exchange inRefundStage(Exchange.Stage stage) {
      return switch (stage) {
        case DEPOSIT_SCREENING_COMPLETED -> screenedExchange();
        case REFUND_TRIGGERED -> refundingExchange();
        case REFUND_UNAVAILABLE -> refundUnavailableExchange();
        case REFUND_FAILED -> refundRefusedExchange();
        case REFUND_COMPLETED -> refundedExchange();
        default -> throw new IllegalArgumentException("No fixture for " + stage);
      };
    }
  }

  @Nested
  class WhenSettled {

    @Test
    void shouldMoveToRefundedWithTheHashAndFeeWhenConfirmed() {
      // given
      var refunding = refundingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(refunding.toBuilder()
        .refund(Objects.requireNonNull(refunding.refund()).settled(COMPLETED_REFUND)).build(),
        Exchange.Stage.REFUND_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUNDED, SOME_REFUND_TIME)));

      // when
      var actual = refunded(refunding, COMPLETED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheStepWhenTheRefundFailed() {
      // given
      var refunding = refundingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(refunding.toBuilder()
        .refund(Objects.requireNonNull(refunding.refund()).settled(FAILED_REFUND)).build(),
        Exchange.Stage.REFUND_FAILED), null));

      // when
      var actual = refunded(refunding, FAILED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldApplyAConfirmationThatArrivesAfterTheTimeout() {
      // given
      var timedOut = refundTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(timedOut.toBuilder()
        .refund(Objects.requireNonNull(timedOut.refund()).settled(COMPLETED_REFUND)).build(),
        Exchange.Stage.REFUND_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUNDED, SOME_REFUND_TIME)));

      // when
      var actual = refunded(timedOut, COMPLETED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOnlyRecordAFailureThatArrivesAfterTheTimeout() {
      // given
      var timedOut = refundTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .refund(Objects.requireNonNull(timedOut.refund()).settled(FAILED_REFUND)).build(), null));

      // when
      var actual = refunded(timedOut, FAILED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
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
      // given
      var posting = refundPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting, Exchange.Stage.REFUND_POSTING_COMPLETED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.POSTED,
        SOME_REFUND_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailThePostingWithinRefundedAndRecordTheRefusedReferenceWhenRefused() {
      // given
      var posting = refundPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting.toBuilder()
        .refusedPostings(List.of(SOME_REFUND_POSTING_REFERENCE)).build(), Exchange.Stage.REFUND_POSTING_FAILED), null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordALateRefusalWithNoStageChange() {
      // given
      var timedOut = refundPostingExchange().failRefundPosting(SOME_REFUND_CLOCK).exchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .refusedPostings(List.of(SOME_REFUND_POSTING_REFERENCE)).build(), null));

      // when
      var actual = new ExchangeStateUpdater().apply(timedOut, timedOut.refundPostingSteps(PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostUnderTheSecondReferenceOnceTheFirstWasRefused() {
      // given
      var posting = refundPostingExchange();
      var refused = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK)).getLast().exchange();

      // when
      var actual = refused.refundPostingReference();

      // then
      assertThat(actual).isEqualTo(SOME_REFUND_POSTING_REFERENCE + ":2");
    }

    @Test
    void shouldIgnoreARefusalOfAnOlderReference() {
      // given
      var posting = refundPostingExchange();
      var refused = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK)).getLast().exchange();

      // when
      var actual = refused.refundPostingSteps(SOME_REFUND_POSTING_REFERENCE, PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldNotDelayARefusedPosting() {
      // when
      var actual = refundPostingExchange().failRefundPosting(SOME_REFUND_CLOCK).exchange().isDelayed();

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class AfterAwaitingApproval {

    @Test
    void shouldMoveToRefundPendingThenRecordTheRefundUnderItsOwnReference() {
      // given
      var declined = declinedExchange();
      var pending = withStages(declined.toBuilder().refundReason(RefundReason.ESTIMATE_DECLINED).build(),
        Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(pending, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
          SOME_REFUND_TIME)),
        new ExchangeChangeResult(pending.toBuilder().refund(RefundTransfer.requested(SOME_UNAPPROVED_REFUND_REFERENCE,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS)).build(),
          new RefundRequested(SOME_EXCHANGE_ID, SOME_UNAPPROVED_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
            SOME_REFUND_ADDRESS)));

      // when
      var actual = unapprovedRefundEntered(declined);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveFromRefundPendingWithoutAStatusChangeOnceTheRefundAddressIsGiven() {
      // given
      var given = declinedExchangeWithoutRefundAddress()
        .stopWithoutRefundAddress(RefundReason.ESTIMATE_DECLINED, SOME_REFUND_CLOCK).exchange()
        .giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
      var expected = new ExchangeChangeResult(withStages(given, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED), null);

      // when
      var actual = given.refundSteps(RefundReason.ESTIMATE_DECLINED, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK)
        .getFirst().apply(given);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveToFailedWhenTheRefundFails() {
      // given
      var refunding = unapprovedRefundingExchange();
      var refused = Objects.requireNonNull(refunding.refund()).settled(FAILED_REFUND);
      var expected = List.of(new ExchangeChangeResult(withStages(refunding.toBuilder().refund(refused).build(),
        Exchange.Stage.REFUND_FAILED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_REFUND_TIME)));

      // when
      var actual = refunded(refunding, FAILED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveToFailedWhenTheRefundTimesOut() {
      // given
      var refunding = unapprovedRefundingExchange();
      var expected = new ExchangeChangeResult(withStages(refunding, Exchange.Stage.REFUND_FAILED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED, SOME_REFUND_TIME));

      // when
      var actual = refunding.failRefund(SOME_REFUND_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMoveToRefundedWhenTheRefundIsConfirmed() {
      // given
      var refunding = unapprovedRefundingExchange();
      var settled = Objects.requireNonNull(refunding.refund()).settled(COMPLETED_REFUND);
      var expected = List.of(new ExchangeChangeResult(withStages(refunding.toBuilder().refund(settled).build(),
        Exchange.Stage.REFUND_COMPLETED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUNDED,
          SOME_REFUND_TIME)));

      // when
      var actual = refunded(refunding, COMPLETED_REFUND);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldWaitForTheRefundsResultInItsOwnStage() {
      // when
      var actual = unapprovedRefundingExchange().awaitsRefund();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotBeDelayedWhileTheRefundIsInFlight() {
      // when
      var actual = unapprovedRefundingExchange().isDelayed();

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"AMOUNT_OUTSIDE_LIMITS, REFUND_TRIGGERED", "ESTIMATE_DECLINED, UNAPPROVED_REFUND_TRIGGERED",
      "APPROVAL_TIMED_OUT, UNAPPROVED_REFUND_TRIGGERED"})
    void shouldRefundInTheStageOfItsReason(RefundReason reason, Exchange.Stage expected) {
      // when
      var actual = reason.refundStage();

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldHaveNoRefundStageBeforeARefundIsDue() {
      // given
      var screened = screenedExchange();

      // when / then
      assertThatThrownBy(screened::refundStage)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no refund due".formatted(SOME_EXCHANGE_ID));
    }
  }

  private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, SOME_REFUND_TIME));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }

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

  @Nested
  class WhenScreeningTheRefund {

    private static final Clock LATER = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME.plusSeconds(60),
      ZoneOffset.UTC);

    @Test
    void shouldMoveToRefundPendingThenAskComplianceServiceToScreenTheAddressOnFile() {
      // given
      var screened = screenedExchange();
      var entered = withStagesAt(SOME_REFUND_SCREENING_TIME, screened.toBuilder().refundReason(SOME_REFUND_REASON)
        .build(), Exchange.Stage.REFUND_SCREENING_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(entered, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
          SOME_REFUND_SCREENING_TIME)),
        new ExchangeChangeResult(entered.toBuilder().refundScreening(RefundScreening.requested(1,
          SOME_REFUND_SCREENING_REFERENCE, SOME_REFUND_ADDRESS)).build(),
          new AddressScreeningRequested(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, Asset.BTC,
            SOME_REFUND_ADDRESS)));

      // when
      var actual = refundScreeningEntered(screened);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldGoThroughCompletedToTheRefundLessTheFeeOnAProceed() {
      // given
      var screening = refundScreeningExchange();
      var proceeded = withStagesAt(SOME_REFUND_SCREENING_DECISION_TIME, screening.toBuilder()
        .refundScreening(RefundScreening.requested(1, SOME_REFUND_SCREENING_REFERENCE, SOME_REFUND_ADDRESS)
          .decided(ScreeningDecision.PROCEED))
        .build(), Exchange.Stage.REFUND_SCREENING_COMPLETED);
      var refunding = withStagesAt(SOME_REFUND_SCREENING_DECISION_TIME, proceeded, Exchange.Stage.REFUND_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(proceeded, null),
        new ExchangeChangeResult(refunding, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
          SOME_REFUND_SCREENING_DECISION_TIME)),
        new ExchangeChangeResult(refunding.toBuilder().refund(RefundTransfer.requested(SOME_REFUND_REFERENCE,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS)).build(),
          new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS)));

      // when
      var actual = refundScreeningDecided(screening, ScreeningDecision.PROCEED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldStopForAnOperatorWithNothingSentOnAnyOtherDecision(ScreeningDecision decision) {
      // given
      var screening = refundScreeningExchange();
      var expected = new ExchangeChangeResult(withStagesAt(SOME_REFUND_SCREENING_DECISION_TIME, screening.toBuilder()
        .refundScreening(Objects.requireNonNull(screening.refundScreening()).decided(decision)).build(),
        Exchange.Stage.REFUND_SCREENING_FAILED), null);

      // when
      var actual = refundScreeningDecided(screening, decision);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(expected));
    }

    @Test
    void shouldWaitForAnOperatorOnceTheScreeningStopped() {
      // when
      var actual = refundScreeningStoppedExchange();

      // then
      assertThat(actual).extracting(Exchange::isDelayed, Exchange::retryOffered, exchange -> exchange.refund())
        .containsExactly(true, true, null);
    }

    @Test
    void shouldStopTheRefundAsUnavailableWhenTheFeeLeavesNothingToSend() {
      // given
      var screening = refundScreeningExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(screening, screening.refundScreeningDecisionSteps(
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, cryptoAmount("0.6", Asset.BTC),
        SOME_REFUND_SCREENING_DECISION_CLOCK)).getLast().exchange();

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, exchange -> exchange.refund())
        .containsExactly(Exchange.Stage.REFUND_UNAVAILABLE, null);
    }

    @Test
    void shouldApplyADecisionThatArrivesAfterTheTimeout() {
      // given
      var timedOut = refundScreeningTimedOutExchange();

      // when
      var actual = refundScreeningDecided(timedOut, ScreeningDecision.PROCEED).getLast().exchange();

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, exchange -> exchange.refund() != null)
        .containsExactly(Exchange.Stage.REFUND_TRIGGERED, true);
    }

    @Test
    void shouldRecordALateRefusalWithNoStageChange() {
      // given
      var timedOut = refundScreeningTimedOutExchange();

      // when
      var actual = refundScreeningDecided(timedOut, ScreeningDecision.REFUSE);

      // then
      assertThat(actual).singleElement().satisfies(change -> {
        assertThat(change.event()).isNull();
        assertThat(change.exchange().getCurrentState()).isEqualTo(Exchange.Stage.REFUND_SCREENING_FAILED);
        assertThat(change.exchange().refundScreening()).extracting(RefundScreening::state)
          .isEqualTo(RefundScreeningState.STOPPED);
      });
    }

    @Test
    void shouldTimeOutOnlyTheScreeningItAwaits() {
      // given
      var screening = refundScreeningExchange();

      // when
      var actual = screening.refundScreeningTimeoutSteps(SECOND_REFUND_SCREENING_REFERENCE,
        SOME_REFUND_SCREENING_DECISION_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTimeOutNoScreeningOnceItStopped() {
      // when
      var actual = refundScreeningStoppedExchange().refundScreeningTimeoutSteps(SOME_REFUND_SCREENING_REFERENCE,
        SOME_REFUND_SCREENING_DECISION_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldApplyNoDecisionForAnAddressNoLongerOnFile() {
      // given
      var changed = refundScreeningTimedOutExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = changed.refundScreeningDecisionSteps(SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED,
        SOME_REFUND_FEE_ESTIMATE, LATER);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldApplyNoDecisionForAnEarlierReference() {
      // given
      var second = refundScreeningEntered(refundScreeningStoppedExchange().setRefundAddress(
        SOME_REFUND_ADDRESS_ORDER).exchange()).getLast().exchange();

      // when
      var actual = second.refundScreeningDecisionSteps(SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED,
        SOME_REFUND_FEE_ESTIMATE, LATER);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTakeAnOperatorsAddressOnceTheScreeningStoppedAndTellTheWorkflow() {
      // given
      var stopped = refundScreeningStoppedExchange();
      var expected = new ExchangeChangeResult(stopped.toBuilder().refundAddress(OTHER_REFUND_ADDRESS)
        .refundAddressOrders(List.of(SOME_REFUND_ADDRESS_ORDER)).build(), new RefundAddressGiven(SOME_EXCHANGE_ID));

      // when
      var actual = stopped.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeRefundTest#screeningInFlight")
    void shouldRefuseAnOperatorsAddressWhileTheScreeningIsInFlight(String name, Exchange exchange) {
      // when / then
      assertThatThrownBy(() -> exchange.setRefundAddress(SOME_REFUND_ADDRESS_ORDER))
        .as(name)
        .isInstanceOf(RefundAddressNotSettableException.class);
    }

    @Test
    void shouldScreenTheOperatorsAddressUnderTheNextNumber() {
      // given
      var given = refundScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = refundScreeningEntered(given).getLast();

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(new ExchangeChangeResult(
        withStagesAt(SOME_REFUND_SCREENING_TIME, given, Exchange.Stage.REFUND_SCREENING_TRIGGERED).toBuilder()
          .refundScreening(RefundScreening.requested(2, SECOND_REFUND_SCREENING_REFERENCE, OTHER_REFUND_ADDRESS))
          .build(),
        new AddressScreeningRequested(SOME_EXCHANGE_ID, SECOND_REFUND_SCREENING_REFERENCE, Asset.BTC,
          OTHER_REFUND_ADDRESS)));
    }

    @Test
    void shouldScreenAgainUnderTheNextNumberOnAnOperatorsRetry() {
      // when
      var actual = retriedAt(refundScreeningStoppedExchange(), LATER);

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening, Exchange::awaitsRetry)
        .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
          RefundScreening.requested(2, SECOND_REFUND_SCREENING_REFERENCE, SOME_REFUND_ADDRESS), false);
    }

    @Test
    void shouldRestartAScreenedRefundsRetryWithAScreening() {
      // when
      var actual = screenedRefundFailedExchange().restartsOnRetry();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldScreenAFailedRefundAgainBeforeItsRetry() {
      // when
      var actual = retriedAt(screenedRefundFailedExchange(), LATER);

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening)
        .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
          RefundScreening.requested(2, SECOND_REFUND_SCREENING_REFERENCE, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldSendAFailedRefundsAmountAgainToTheAddressOnFileOnceScreened() {
      // given
      var refused = refundScreeningDecided(retriedAt(screenedRefundFailedExchange(), LATER),
        ScreeningDecision.REFUSE).getLast().exchange();
      var rescreened = refundScreeningEntered(refused.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange())
        .getLast().exchange();

      // when
      var actual = refundScreeningDecided(rescreened, ScreeningDecision.PROCEED).getLast();

      // then
      var reference = SOME_REFUND_REFERENCE + ":2";
      assertThat(actual.exchange()).extracting(Exchange::getCurrentState, Exchange::refund)
        .containsExactly(Exchange.Stage.REFUND_TRIGGERED, RefundTransfer.requested(reference, 2,
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, OTHER_REFUND_ADDRESS));
      assertThat(actual.event()).isEqualTo(new RefundRequested(SOME_EXCHANGE_ID, reference, SOME_REFUNDED_AMOUNT,
        OTHER_REFUND_ADDRESS));
    }

    @Test
    void shouldKeepTheRetryOfAFailedRefundNeverScreened() {
      // when
      var actual = refundRefusedExchange().restartsOnRetry();

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"REFUND_SCREENING_TRIGGERED", "REFUND_SCREENING_FAILED"})
    void shouldHaveTheRefundStillToRequestWhileItIsScreened(Exchange.Stage stage) {
      // given
      var exchange = stage == Exchange.Stage.REFUND_SCREENING_TRIGGERED
        ? refundScreeningExchange()
        : refundScreeningStoppedExchange();

      // when
      var actual = exchange.isRefundDecided();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldKnowTheScreeningOfTheAddressOnFileIsInFlight() {
      // when
      var actual = refundScreeningExchange().screensAddressOnFile();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldKnowNoScreeningOfTheAddressOnFileIsInFlightOnceItStopped() {
      // when
      var actual = refundScreeningStoppedExchange().screensAddressOnFile();

      // then
      assertThat(actual).isFalse();
    }
  }

  static Stream<Arguments> screeningInFlight() {
    return Stream.of(
      Arguments.of("screening", refundScreeningExchange()),
      Arguments.of("screened and refunding", screenedRefundingExchange()));
  }

  private static Exchange withStagesAt(Instant at, Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, at));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }

  @Nested
  class WhenAnOperatorGivesARefundAddress {

    @Test
    void shouldReplaceTheAddressOnFileWithNoStageChangeAndNoEvent() {
      // given
      var created = createdExchange();
      var expected = new ExchangeChangeResult(created.toBuilder().refundAddress(OTHER_REFUND_ADDRESS)
        .refundAddressOrders(List.of(SOME_REFUND_ADDRESS_ORDER)).build(), null);

      // when
      var actual = created.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldTellTheWorkflowWhenTheExchangeWaitsForARefundAddress() {
      // given
      var pending = refundAddressMissingExchange();
      var expected = new ExchangeChangeResult(pending.toBuilder().refundAddress(OTHER_REFUND_ADDRESS)
        .refundAddressOrders(List.of(SOME_REFUND_ADDRESS_ORDER)).build(), new RefundAddressGiven(SOME_EXCHANGE_ID));

      // when
      var actual = pending.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldDropTheGuestsKeyWithTheGuestsAddress() {
      // given
      var unrequested = refundAddressGivenExchange().failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK)
        .exchange();

      // when
      var actual = unrequested.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // then
      assertThat(actual.refundAddressKey()).isNull();
    }

    @Test
    void shouldKeepEveryOrder() {
      // given
      var first = createdExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = first.setRefundAddress(OTHER_REFUND_ADDRESS_ORDER).exchange();

      // then
      assertThat(actual.refundAddressOrders()).containsExactly(SOME_REFUND_ADDRESS_ORDER, OTHER_REFUND_ADDRESS_ORDER);
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeRefundTest#settableExchanges")
    void shouldTakeARefundAddressUntilTheRefundIsRequested(String name, Exchange exchange) {
      // when
      var actual = exchange.refundAddressSettable();

      // then
      assertThat(actual).as(name).isTrue();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeRefundTest#unsettableExchanges")
    void shouldRefuseARefundAddressOnceTheRefundIsRequestedOrNothingIsRefunded(String name, Exchange exchange) {
      // when / then
      assertThatThrownBy(() -> exchange.setRefundAddress(SOME_REFUND_ADDRESS_ORDER))
        .as(name)
        .isInstanceOf(RefundAddressNotSettableException.class)
        .hasMessage("Exchange %s takes no Refund Address now".formatted(exchange.publicId()));
    }

    @Test
    void shouldKnowARetryOfAnyOrder() {
      // given
      var twice = createdExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange()
        .setRefundAddress(OTHER_REFUND_ADDRESS_ORDER).exchange();

      // when
      var actual = twice.refundAddressSetWith(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotTakeANewKeyForARetry() {
      // when
      var actual = operatorRefundAddressGivenExchange().refundAddressSetWith(OTHER_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq, Guest lost the link",
      "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4, Another reason"})
    void shouldRefuseTheKeyOfAnOrderWithAnotherAddressOrReason(String address, String reason) {
      // given
      var reused = new RefundAddressOrder(SOME_REFUND_ADDRESS_ORDER.idempotencyKey(), address, reason);

      // when / then
      assertThatThrownBy(() -> operatorRefundAddressGivenExchange().refundAddressSetWith(reused))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key ops-refund-1 was already used for a different Refund Address");
    }
  }

  static Stream<Arguments> settableExchanges() {
    return Stream.of(
      Arguments.of("Waiting", createdExchange()),
      Arguments.of("Awaiting Approval", awaitingApprovalExchange()),
      Arguments.of("Refund Pending, none on file", refundAddressMissingExchange()),
      Arguments.of("screened", screenedExchange()),
      Arguments.of("refund unrequested", refundUnrequestedExchange()),
      Arguments.of("held for a review", heldExchange()),
      Arguments.of("released by a review", reviewReleasedExchange()),
      Arguments.of("refused by a review", reviewRefusedExchange()));
  }

  static Stream<Arguments> unsettableExchanges() {
    return Stream.of(
      Arguments.of("Refund Pending, Guest's address on file", refundAddressGivenExchange()),
      Arguments.of("Refund Pending, operator's address on file", operatorRefundAddressGivenExchange()),
      Arguments.of("REFUND_TRIGGERED", refundingExchange()),
      Arguments.of("REFUND_FAILED with a transfer recorded", refundRefusedExchange()),
      Arguments.of("UNAPPROVED_REFUND_TRIGGERED", unapprovedRefundingExchange()),
      Arguments.of("Refunded", refundedExchange()),
      Arguments.of("REFUND_UNAVAILABLE", refundUnavailableExchange()),
      Arguments.of("Finished", paidOutExchange()),
      Arguments.of("Expired", expiredExchange()));
  }
}
