package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.extraDepositDropLoss;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.CooldownReviewNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.ReportNotDueException;
import com.cryptoswap.exchange.domain.exceptions.RescreenNotOfferedException;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class ExtraDepositTest {

  private static final String OPERATOR = "ops-alice";
  private static final String RETURN_KEY = "5d1c0e2f-3a4b-4c5d-8e6f-7a8b9c0d1e2f";
  private static final String CLOSE_KEY = "6e2d1f3a-4b5c-4d6e-9f7a-8b9c0d1e2f3a";
  private static final String RETRY_KEY = "7f3e2a4b-5c6d-4e7f-8a8b-9c0d1e2f3a4b";
  private static final String RETURN_HASH = "0xabc123";
  private static final CryptoAmount ETH_FEE = eth("0.002");
  private static final String PREFIX = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);

  private static CryptoAmount eth(String value) {
    return cryptoAmount(value, Asset.ETH);
  }

  private static ExtraDeposit confirming() {
    return ExtraDeposit.firstSeen(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, wrongAssetSeen(0),
      ExtraDeposit.Kind.IRREGULAR,
      REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK);
  }

  private static List<ExtraDepositChange> run(ExtraDeposit deposit,
    List<Function<ExtraDeposit, ExtraDepositChange>> steps) {
    var changes = new ArrayList<ExtraDepositChange>();
    var current = deposit;
    for (var step : steps) {
      var change = step.apply(current);
      changes.add(change);
      current = change.deposit();
    }
    return List.copyOf(changes);
  }

  private static ExtraDeposit last(ExtraDeposit deposit, List<Function<ExtraDeposit, ExtraDepositChange>> steps) {
    return run(deposit, steps).getLast().deposit();
  }

  private static ExtraDeposit postingTriggered() {
    var confirmed = confirming().toBuilder().confirmations(12).build();
    return last(confirmed, confirmed.dueSteps(null, SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDeposit posted() {
    var triggered = postingTriggered();
    return last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDepositOrder returnOrder(@Nullable CryptoAmount fee) {
    return new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, RETURN_KEY, SOME_REFUND_ADDRESS, "Sent USDT by mistake",
      OPERATOR, fee, SOME_DEPOSIT_TIME, false);
  }

  private static ExtraDepositOrder closeOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, CLOSE_KEY, null, "Returned by hand", OPERATOR, null,
      SOME_DEPOSIT_TIME, false);
  }

  private static ExtraDepositOrder retryOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.RETRY, RETRY_KEY, null, "Ledger fixed", OPERATOR, null,
      SOME_DEPOSIT_TIME, false);
  }

  private static ExtraDeposit returnTriggered() {
    var ordered = posted().ordered(returnOrder(ETH_FEE), false);
    return last(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDeposit withStatus(ExtraDeposit deposit, ExtraDeposit.Status status, @Nullable String reason,
    UserDetails by, Clock clock) {
    var history = new ArrayList<>(deposit.statusHistory());
    history.add(ExtraDepositHistory.newStatus(status, by, reason, clock));
    return deposit.toBuilder().statusHistory(history).build();
  }

  private static ExtraDeposit withStatus(ExtraDeposit deposit, ExtraDeposit.Status status) {
    return withStatus(deposit, status, null, UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK);
  }

  @Nested
  class WhenFirstSeen {

    @Test
    void shouldBeConfirmingWithTheConfirmationsItsAssetNeeds() {
      // given
      var expected = ExtraDeposit.builder()
        .publicId(confirming().publicId())
        .exchangeId(SOME_EXCHANGE_ID)
        .depositAddress(SOME_DEPOSIT_ADDRESS)
        .transferId(EXTRA_TRANSFER_ID)
        .transactionHash(EXTRA_TRANSACTION_HASH)
        .amount(eth("1.25"))
        .confirmations(0)
        .requiredConfirmations(12)
        .belowMinimum(false)
        .firstSeenAt(SOME_DEPOSIT_TIME)
        .droppedAt(null)
        .delayed(false)
        .depositReturn(null)
        .orders(List.of())
        .statusHistory(List.of(ExtraDepositHistory.newStatus(ExtraDeposit.Status.CONFIRMING, UserDetails.SYSTEM_USER,
          null, SOME_DEPOSIT_CLOCK)))
        .kind(ExtraDeposit.Kind.IRREGULAR)
        .reviewActions(List.of())
        .build();

      // when
      var actual = confirming();

      // then
      assertThat(actual).isEqualTo(expected);
      assertThat(actual.countsAsOpen()).isTrue();
    }

    @Test
    void shouldTakeTheSameIdForTheSameExchangeAndTransfer() {
      // when
      var actual = confirming().publicId();

      // then
      assertThat(actual).isEqualTo(confirming().publicId());
    }

    @Test
    void shouldNotCountADepositBelowTheMinimumAsOpen() {
      // given
      var small = new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, eth("0.001"), 0);

      // when
      var actual = ExtraDeposit.firstSeen(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, small, ExtraDeposit.Kind.IRREGULAR,
        REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual.belowMinimum()).isTrue();
      assertThat(actual.countsAsOpen()).isFalse();
      assertThat(actual.isSettled()).isFalse();
    }
  }

  @Nested
  class References {

    @Test
    void shouldNameEachStepUnderTheTransfersHash() {
      // when
      var actual = postingTriggered().awaitedReference();

      // then
      assertThat(actual).contains(PREFIX + ":DEPOSIT:1");
    }

    @Test
    void shouldFitTheLongestReferenceIn64Characters() {
      // given
      var deposit = confirming();

      // when
      var actual = List.of(ExtraDeposit.Step.values()).stream().map(step -> deposit.referenceOf(step, 9999))
        .mapToInt(String::length).max().orElseThrow();

      // then
      assertThat(actual).isLessThanOrEqualTo(64);
    }

    @Test
    void shouldReadTheHashBackOnlyFromAnExtraDepositReference() {
      // when
      var actual = ExtraDeposit.referenceHashIn(PREFIX + ":RETURN:2");

      // then
      assertThat(actual).contains(ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID));
      assertThat(ExtraDeposit.isExtraDepositReference(SOME_EXCHANGE_ID + ":DEPOSIT_POSTING_TRIGGERED")).isFalse();
      assertThat(ExtraDeposit.isExtraDepositReference(SOME_EXCHANGE_ID + ":Xshort:DEPOSIT:1")).isFalse();
    }

    @Test
    void shouldNameTheWorkflowWith12HexOfTheTransfersHash() {
      // when
      var actual = confirming().workflowId();

      // then
      assertThat(actual).isEqualTo("extra-deposit-" + SOME_EXCHANGE_ID + "-"
        + Sha256.hex(EXTRA_TRANSFER_ID).substring(0, 12));
    }

    @Test
    void shouldTakeTheNextNumberForARetryAfterARefusal() {
      // given
      var triggered = postingTriggered();
      var refused = last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK));
      var ordered = refused.ordered(retryOrder(), false);

      // when
      var actual = last(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK))
        .awaitedReference();

      // then
      assertThat(actual).contains(PREFIX + ":DEPOSIT:2");
    }

    @Test
    void shouldKeepTheReferenceForARetryAfterATimeout() {
      // given
      var delayed = postingTriggered().timedOut(PREFIX + ":DEPOSIT:1").deposit();
      var ordered = delayed.ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      var expectedDeposit = ordered.toBuilder().delayed(false)
        .orders(List.of(retryOrder().done())).build();
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(expectedDeposit,
        new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, PREFIX + ":DEPOSIT:1", ExtraDeposit.DEPOSIT_RECEIVED,
          List.of(new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, eth("1.25")),
            new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, eth("1.25")))))));
    }
  }

  @Nested
  class WhenReported {

    @Test
    void shouldRaiseTheConfirmations() {
      // given
      var deposit = confirming();

      // when
      var actual = run(deposit, deposit.reportedSteps(wrongAssetSeen(5), SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(deposit.toBuilder().confirmations(5).build(),
        null)));
    }

    @Test
    void shouldChangeNothingForAReportWithNoMoreConfirmations() {
      // given
      var deposit = confirming().toBuilder().confirmations(5).build();

      // when
      var actual = deposit.reportedSteps(wrongAssetSeen(5), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldChangeNothingForAReportOnceConfirmed() {
      // when
      var actual = posted().reportedSteps(wrongAssetSeen(40), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldWaitForAReportWhileConfirming() {
      // when
      var actual = confirming().dueSteps(null, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class WhenConfirmed {

    @Test
    void shouldConfirmThenRequestTheDepositPosting() {
      // given
      var deposit = confirming().toBuilder().confirmations(12).build();
      var confirmed = withStatus(deposit, ExtraDeposit.Status.CONFIRMED);
      var triggered = withStatus(confirmed, ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
      var expected = List.of(new ExtraDepositChange(confirmed, null),
        new ExtraDepositChange(triggered, new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, PREFIX + ":DEPOSIT:1",
          ExtraDeposit.DEPOSIT_RECEIVED, List.of(
            new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, eth("1.25")),
            new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, eth("1.25"))))));

      // when
      var actual = run(deposit, deposit.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldAwaitThePostingWithinThePostingTimeout() {
      // given
      var exchange = createdExchange().toBuilder()
        .extraDeposits(List.of(postingTriggered())).build();
      var timeout = new PostingTimeout(Duration.ofMinutes(30));
      var refundTimeout = new RefundTimeout(Duration.ofHours(2));

      // when
      var actual = exchange.extraDepositStep(EXTRA_TRANSFER_ID, timeout, refundTimeout,
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT), SOME_HOLDING_MOVE_DELAY);

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":DEPOSIT:1",
        Duration.ofMinutes(30))));
    }
  }

  @Nested
  class WhenPosted {

    @Test
    void shouldCompleteThePosting() {
      // given
      var triggered = postingTriggered();

      // when
      var actual = run(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(triggered,
        ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED), null)));
      assertThat(actual.getLast().deposit().isReturnable()).isTrue();
      assertThat(actual.getLast().deposit().countsAsOpen()).isTrue();
    }

    @Test
    void shouldRecordARefusalWithItsReason() {
      // given
      var triggered = postingTriggered();

      // when
      var actual = last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(withStatus(triggered, ExtraDeposit.Status.DEPOSIT_POSTING_FAILED,
        "ledger-service refused the Posting", UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK));
      assertThat(actual.offersRetry()).isTrue();
    }

    @Test
    void shouldIgnoreAResultForAnotherReference() {
      // when
      var actual = postingTriggered().postedSteps(PREFIX + ":DEPOSIT:2", PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldIgnoreAResultAgain() {
      // when
      var actual = posted().postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class WhenTimedOut {

    @Test
    void shouldMarkTheDepositDelayedOnce() {
      // given
      var triggered = postingTriggered();
      var delayed = triggered.timedOut(PREFIX + ":DEPOSIT:1").deposit();

      // when
      var actual = delayed.timedOut(PREFIX + ":DEPOSIT:1").deposit();

      // then
      assertThat(actual).isEqualTo(triggered.toBuilder().delayed(true).build());
      assertThat(actual.offersRetry()).isTrue();
    }

    @Test
    void shouldIgnoreATimeoutForAnotherReference() {
      // given
      var triggered = postingTriggered();

      // when
      var actual = triggered.timedOut(PREFIX + ":RETURN:1").deposit();

      // then
      assertThat(actual).isEqualTo(triggered);
    }

    @Test
    void shouldClearTheDelayWhenTheResultArrives() {
      // given
      var delayed = postingTriggered().timedOut(PREFIX + ":DEPOSIT:1").deposit();

      // when
      var actual = last(delayed, delayed.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.delayed()).isFalse();
    }
  }

  @Nested
  class WhenOrderedToReturn {

    @Test
    void shouldWithholdTheEthFeeAndRequestTheReturn() {
      // given
      var ordered = posted().ordered(returnOrder(ETH_FEE), false);
      var done = ordered.toBuilder().orders(List.of(returnOrder(ETH_FEE).done()))
        .depositReturn(new ExtraDepositReturn(1, RETURN_KEY, SOME_REFUND_ADDRESS, eth("1.248"), ETH_FEE,
          TransferState.REQUESTED, null, null))
        .build();
      var expected = List.of(new ExtraDepositChange(withStatus(done, ExtraDeposit.Status.RETURN_TRIGGERED,
        "Sent USDT by mistake", new UserDetails(OPERATOR), SOME_DEPOSIT_CLOCK),
        new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, PREFIX + ":RETURN:1", EXTRA_TRANSFER_ID,
          SOME_DEPOSIT_ADDRESS, SOME_REFUND_ADDRESS, eth("1.248"))));

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldReturnAStablecoinWhole() {
      // given
      var seen = new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, cryptoAmount("150", Asset.USDT), 12);
      var deposit = ExtraDeposit.firstSeen(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, seen, ExtraDeposit.Kind.IRREGULAR,
        REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK);
      var triggered = last(deposit, deposit.dueSteps(null, SOME_DEPOSIT_CLOCK));
      var postedUsdt = last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK)).ordered(returnOrder(null), false);

      // when
      var actual = last(postedUsdt, postedUsdt.dueSteps(null, SOME_DEPOSIT_CLOCK))
        .depositReturn();

      // then
      assertThat(actual).isEqualTo(new ExtraDepositReturn(1, RETURN_KEY, SOME_REFUND_ADDRESS,
        cryptoAmount("150", Asset.USDT), cryptoAmount("0", Asset.USDT), TransferState.REQUESTED, null, null));
    }

    @Test
    void shouldRefuseAReturnNoLargerThanTheFee() {
      // given
      var deposit = posted();

      // when / then
      assertThatThrownBy(() -> deposit.ordered(returnOrder(eth("1.25")), false))
        .isInstanceOf(DepositBelowNetworkFeeException.class);
    }

    @Test
    void shouldRefuseAReturnBeforeThePosting() {
      // given
      var deposit = postingTriggered();

      // when / then
      assertThatThrownBy(() -> deposit.ordered(returnOrder(ETH_FEE), false))
        .isInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no RETURN order in status DEPOSIT_POSTING_TRIGGERED"
          .formatted(deposit.publicId()));
    }

    @Test
    void shouldAnswerARepeatOfTheSameOrderWithNoChange() {
      // given
      var ordered = posted().ordered(returnOrder(ETH_FEE), false);

      // when
      var actual = ordered.ordered(returnOrder(eth("0.003")), false);

      // then
      assertThat(actual).isEqualTo(ordered);
    }

    @Test
    void shouldRefuseTheSameKeyForAnotherOrder() {
      // given
      var ordered = posted().ordered(returnOrder(ETH_FEE), false);
      var other = new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, RETURN_KEY, "bc1qother", "Other", OPERATOR,
        ETH_FEE, SOME_DEPOSIT_TIME, false);

      // when / then
      assertThatThrownBy(() -> ordered.ordered(other, false)).isInstanceOf(IdempotencyException.class);
    }

    @Test
    void shouldRefuseASecondOrderWhileOneIsPending() {
      // given
      var ordered = posted().ordered(returnOrder(ETH_FEE), false);

      // when / then
      assertThatThrownBy(() -> ordered.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
    }
  }

  @Nested
  class WhenReturnSettled {

    @Test
    void shouldPostACompletedReturnWithTheFeeWithheldAndPaid() {
      // given
      var triggered = returnTriggered();
      var result = new TransferResult(TransferOutcome.COMPLETED, RETURN_HASH, eth("0.0015"));
      var settled = triggered.toBuilder().depositReturn(new ExtraDepositReturn(1, RETURN_KEY, SOME_REFUND_ADDRESS,
        eth("1.248"), ETH_FEE, TransferState.COMPLETED, RETURN_HASH, eth("0.0015"))).build();
      var completed = withStatus(settled, ExtraDeposit.Status.RETURN_COMPLETED);
      var postingTriggered = withStatus(completed, ExtraDeposit.Status.RETURN_POSTING_TRIGGERED);
      var expected = List.of(new ExtraDepositChange(completed, null),
        new ExtraDepositChange(postingTriggered, new ExtraDepositPostingRequested(SOME_EXCHANGE_ID,
          PREFIX + ":RETURNED:1", ExtraDeposit.DEPOSIT_RETURNED, List.of(
            new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, eth("1.25")),
            new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, eth("1.248")),
            new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, ETH_FEE),
            new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, eth("0.0015")),
            new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, eth("0.0015"))))));

      // when
      var actual = run(triggered, triggered.transferSteps(PREFIX + ":RETURN:1", result, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldSettleOnceTheReturnIsPosted() {
      // given
      var triggered = returnTriggered();
      var postingTriggered = last(triggered, triggered.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.COMPLETED, RETURN_HASH, null), SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(postingTriggered, postingTriggered.postedSteps(PREFIX + ":RETURNED:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_POSTING_COMPLETED);
      assertThat(actual.isSettled()).isTrue();
      assertThat(actual.countsAsOpen()).isFalse();
    }

    @Test
    void shouldPostTheFeeOfAFailedReturnAndOfferAnotherReturn() {
      // given
      var triggered = returnTriggered();
      var result = new TransferResult(TransferOutcome.FAILED, null, eth("0.0007"));

      // when
      var actual = run(triggered, triggered.transferSteps(PREFIX + ":RETURN:1", result, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getLast().event()).isEqualTo(new ExtraDepositPostingRequested(SOME_EXCHANGE_ID,
        PREFIX + ":FEE:1", ExtraDeposit.RETURN_FAILED_FEE, List.of(
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, eth("0.0007")),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, eth("0.0007")))));
      var feePosted = last(actual.getLast().deposit(), actual.getLast().deposit().postedSteps(PREFIX + ":FEE:1",
        PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));
      assertThat(feePosted.isReturnable()).isTrue();
    }

    static Stream<ExtraDepositOrder> ordersRefusedWhileTheFeePostingIsRefused() {
      return Stream.of(new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, "fee-refused-return", SOME_REFUND_ADDRESS,
        "Again", OPERATOR, ETH_FEE, SOME_DEPOSIT_TIME, false), closeOrder());
    }

    @ParameterizedTest
    @MethodSource("ordersRefusedWhileTheFeePostingIsRefused")
    void shouldRefuseAReturnOrACloseWhileTheFeePostingIsRefused(ExtraDepositOrder order) {
      // given
      var refused = feeRefused();

      // when / then
      assertThatThrownBy(() -> refused.ordered(order, false))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no %s order in status RETURN_FEE_POSTING_FAILED"
          .formatted(refused.publicId(), order.kind()));
    }

    @Test
    void shouldOnlyRecordADropWhileTheFeePostingIsRefusedAndKeepItsRetry() {
      // given
      var refused = feeRefused();

      // when
      var dropped = last(refused, refused.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(dropped.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_FEE_POSTING_FAILED);
      assertThat(dropped.isReportedDropped()).isTrue();
      assertThat(dropped.offersRetry()).isTrue();
    }

    @Test
    void shouldRequestNoReversalWhileTheFeePostingIsRefused() {
      // given
      var refused = feeRefused();
      var dropped = last(refused, refused.droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = dropped.dueSteps(null, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldReverseADroppedDepositOnceItsRetriedFeeIsPosted() {
      // given
      var refused = feeRefused();
      var dropped = last(refused, refused.droppedSteps(SOME_DEPOSIT_CLOCK)).ordered(retryOrder(), false);
      var retried = last(dropped, dropped.dueSteps(null, SOME_DEPOSIT_CLOCK));
      var feePosted = last(retried, retried.postedSteps(retried.awaitedReference().orElseThrow(),
        PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(feePosted, feePosted.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(feePosted.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_FEE_POSTING_COMPLETED);
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.event()).extracting("reference").isEqualTo(PREFIX + ":DROPPED:1");
    }

    @Test
    void shouldReturnAgainOnceTheRetriedFeeIsPosted() {
      // given
      var refused = feeRefused().ordered(retryOrder(), false);
      var retried = last(refused, refused.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(retried, retried.postedSteps(retried.awaitedReference().orElseThrow(), PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.isReturnable()).isTrue();
    }

    private static ExtraDeposit feeRefused() {
      var triggered = returnTriggered();
      var failed = last(triggered, triggered.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.FAILED, null, eth("0.0007")), SOME_DEPOSIT_CLOCK));
      return last(failed, failed.postedSteps(PREFIX + ":FEE:1", PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK));
    }

    @Test
    void shouldNumberTheSecondReturnAttempt() {
      // given
      var triggered = returnTriggered();
      var failed = last(triggered, triggered.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.FAILED, null, null), SOME_DEPOSIT_CLOCK));
      var again = new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, CLOSE_KEY, SOME_REFUND_ADDRESS, "Again",
        OPERATOR, ETH_FEE, SOME_DEPOSIT_TIME, false);
      var ordered = failed.ordered(again, false);

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().returnAttempt()).isEqualTo(2);
      assertThat(actual.event()).isEqualTo(new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, PREFIX + ":RETURN:2",
        EXTRA_TRANSFER_ID, SOME_DEPOSIT_ADDRESS, SOME_REFUND_ADDRESS, eth("1.248")));
    }

    @Test
    void shouldIgnoreAResultForAnotherReference() {
      // when
      var actual = returnTriggered().transferSteps(PREFIX + ":RETURN:2",
        new TransferResult(TransferOutcome.COMPLETED, RETURN_HASH, null), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class WhenClosed {

    @Test
    void shouldCloseOnTheOperatorsOrder() {
      // given
      var ordered = posted().ordered(closeOrder(), false);
      var done = ordered.toBuilder().orders(List.of(closeOrder().done())).build();

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(done, ExtraDeposit.Status.CLOSED,
        "Returned by hand", new UserDetails(OPERATOR), SOME_DEPOSIT_CLOCK), null)));
      assertThat(actual.getLast().deposit().isSettled()).isTrue();
    }

    @Test
    void shouldReverseTheDepositPostingWhenAClosedRecordIsDropped() {
      // given
      var closed = closed();
      var dropped = closed.toBuilder().droppedAt(SOME_DEPOSIT_CLOCK.instant()).build();

      // when
      var actual = run(closed, closed.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(dropped,
        ExtraDeposit.Status.DROP_POSTING_TRIGGERED, "The custody vendor reports the transfer dropped",
        UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK), dropPosting(PREFIX + ":DROPPED:1"))));
    }

    @Test
    void shouldRequestAReversalWhoseResultNeverCameAgainUnderTheSameReference() {
      // given
      var dropped = closedAndDropped().ordered(retryOrder(), false);

      // when
      var actual = run(dropped, dropped.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(closedAndDropped().offersRetry()).isTrue();
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.event()).isEqualTo(dropPosting(PREFIX + ":DROPPED:1"));
    }

    @Test
    void shouldChangeNothingWhenAClosedRecordIsDroppedAgain() {
      // given
      var dropped = closedAndDropped();

      // when
      var actual = dropped.droppedSteps(SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = PostingOutcome.class)
    void shouldApplyTheResultOfAClosedRecordsReversal(PostingOutcome outcome) {
      // given
      var dropped = closedAndDropped();

      // when
      var actual = last(dropped, dropped.postedSteps(PREFIX + ":DROPPED:1", outcome, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(outcome == PostingOutcome.POSTED
        ? ExtraDeposit.Status.DROP_POSTING_COMPLETED
        : ExtraDeposit.Status.DROP_POSTING_FAILED);
      assertThat(actual.offersRetry()).isEqualTo(outcome == PostingOutcome.REFUSED);
    }

    @Test
    void shouldRequestTheRefusedReversalOfAClosedRecordAgainUnderTheNextReference() {
      // given
      var dropped = closedAndDropped();
      var refused = last(dropped, dropped.postedSteps(PREFIX + ":DROPPED:1", PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK)).ordered(retryOrder(), false);

      // when
      var actual = run(refused, refused.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.event()).isEqualTo(dropPosting(PREFIX + ":DROPPED:2"));
    }

    static Stream<ExtraDepositOrder> ordersRefusedOnADroppedClosedRecord() {
      return Stream.of(new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, "closed-dropped-return",
        SOME_REFUND_ADDRESS, "Again", OPERATOR, ETH_FEE, SOME_DEPOSIT_TIME, false),
        new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, "closed-dropped-close", null, "Again", OPERATOR, null,
          SOME_DEPOSIT_TIME, false));
    }

    @ParameterizedTest
    @MethodSource("ordersRefusedOnADroppedClosedRecord")
    void shouldRefuseAReturnOrACloseOfADroppedClosedRecord(ExtraDepositOrder order) {
      // given
      var dropped = closedAndDropped();

      // when / then
      assertThatThrownBy(() -> dropped.ordered(order, false))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no %s order in status DROP_POSTING_TRIGGERED"
          .formatted(dropped.publicId(), order.kind()));
    }

    @ParameterizedTest
    @EnumSource(value = PostingOutcome.class)
    void shouldStaySettledForTheExchangeThroughTheReversal(PostingOutcome outcome) {
      // given
      var dropped = closedAndDropped();

      // when
      var actual = last(dropped, dropped.postedSteps(PREFIX + ":DROPPED:1", outcome, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(List.of(dropped.isSettled(), dropped.wasClosed(), dropped.keepsTheAddress(),
        dropped.countsAsOpen(), dropped.restartsTheCooldown(), actual.isSettled(), actual.keepsTheAddress(),
        actual.countsAsOpen(), actual.restartsTheCooldown()))
        .isEqualTo(List.of(true, true, false, false, false, true, false, false, false));
    }

    private static ExtraDeposit closed() {
      var ordered = posted().ordered(closeOrder(), false);
      return last(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit closedAndDropped() {
      var closed = closed();
      return last(closed, closed.droppedSteps(SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDepositPostingRequested dropPosting(String reference) {
      return new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, reference, ExtraDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, eth("1.25")),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, eth("1.25"))));
    }

    @Test
    void shouldOfferNoRetryWithNothingToRetry() {
      // given
      var deposit = posted();

      // when / then
      assertThatThrownBy(() -> deposit.ordered(retryOrder(), false))
        .isInstanceOf(ExtraDepositRetryNotOfferedException.class)
        .hasMessage("Extra deposit %s offers no retry in status DEPOSIT_POSTING_COMPLETED"
          .formatted(deposit.publicId()));
    }
  }

  @Nested
  class WhenClosedWhileConfirming {

    private static final String LATE = "The transfer confirmed after an operator closed the record";

    @Test
    void shouldCloseAConfirmingRecordOnceTheCooldownHasEnded() {
      // given
      var ordered = confirming().ordered(closeOrder(), true);
      var done = ordered.toBuilder().orders(List.of(closeOrder().done())).build();

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(done, ExtraDeposit.Status.CLOSED,
        "Returned by hand", new UserDetails(OPERATOR), SOME_DEPOSIT_CLOCK), null)));
    }

    @Test
    void shouldSettleAConfirmingRecordClosedWithoutKeepingTheAddress() {
      // when
      var actual = closedConfirming();

      // then
      assertThat(List.of(actual.isSettled(), actual.wasClosed(), actual.closedWhileConfirming(),
        actual.keepsTheAddress(), actual.countsAsOpen(), actual.isReturnable(), actual.offersRetry()))
        .isEqualTo(List.of(true, true, true, false, false, false, false));
    }

    @Test
    void shouldRefuseACloseOfAConfirmingRecordBeforeTheCooldownHasEnded() {
      // given
      var deposit = confirming();

      // when / then
      assertThatThrownBy(() -> deposit.ordered(closeOrder(), false))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no CLOSE order in status CONFIRMING".formatted(deposit.publicId()));
    }

    @Test
    void shouldRefuseASecondCloseOfAConfirmingRecordWhileTheFirstIsPending() {
      // given
      var ordered = confirming().ordered(closeOrder(), true);
      var second = new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, "close-again", null, "Again", OPERATOR, null,
        SOME_DEPOSIT_TIME, false);

      // when / then
      assertThatThrownBy(() -> ordered.ordered(second, true))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no CLOSE order in status CONFIRMING".formatted(ordered.publicId()));
    }

    @Test
    void shouldRefuseACloseOfAConfirmingRecordThatHasItsConfirmations() {
      // given
      var confirmed = confirming().toBuilder().confirmations(12).build();

      // when / then
      assertThatThrownBy(() -> confirmed.ordered(closeOrder(), true))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no CLOSE order in status CONFIRMING".formatted(confirmed.publicId()));
    }

    @Test
    void shouldLetTheCloseLapseWhenTheTransferConfirmsBeforeItIsCarriedOut() {
      // given
      var ordered = confirming().ordered(closeOrder(), true);
      var reported = last(ordered, ordered.reportedSteps(wrongAssetSeen(12), SOME_DEPOSIT_CLOCK));
      var triggered = last(reported, reported.dueSteps(null, SOME_DEPOSIT_CLOCK));
      var posted = last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // when
      var actual = posted.dueSteps(null, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
      assertThat(List.of(triggered.getCurrentState(), triggered.pendingOrder().isEmpty(), posted.wasClosed(),
        posted.isReturnable())).isEqualTo(List.of(ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED, true, false, true));
    }

    @Test
    void shouldTellACloseWhileConfirmingFromACloseAfterThePosting() {
      // given
      var closedAfterPosting = closed();
      var confirming = confirming();

      // when
      var actual = List.of(closedConfirming().closedWhileConfirming(), closedAfterPosting.closedWhileConfirming(),
        confirming.closedWhileConfirming(), reopened().closedWhileConfirming());

      // then
      assertThat(actual).isEqualTo(List.of(true, false, false, true));
    }

    @Test
    void shouldReopenAndRequestTheDepositPostingOnALateConfirmation() {
      // given
      var closed = closedConfirming();
      var expected = withStatus(closed.toBuilder().confirmations(12).build(),
        ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED, LATE, UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK);

      // when
      var actual = run(closed, closed.reportedSteps(wrongAssetSeen(12), SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(expected, depositPosting(PREFIX + ":DEPOSIT:1"))));
    }

    static Stream<ExtraDeposit> reportsThatChangeNothing() {
      return Stream.of(closedConfirming(), reopened(), reopenedAndPosted(PostingOutcome.POSTED));
    }

    @ParameterizedTest
    @MethodSource("reportsThatChangeNothing")
    void shouldChangeNothingForAShortOrRepeatedReport(ExtraDeposit deposit) {
      // when
      var actual = deposit.getCurrentState() == ExtraDeposit.Status.CLOSED
        ? deposit.reportedSteps(wrongAssetSeen(11), SOME_DEPOSIT_CLOCK)
        : deposit.reportedSteps(wrongAssetSeen(40), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldNotReopenARecordClosedAfterItsPosting() {
      // given
      var closed = closed();

      // when
      var actual = closed.reportedSteps(wrongAssetSeen(40), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = PostingOutcome.class)
    void shouldApplyTheResultOfAReopenedRecordsPosting(PostingOutcome outcome) {
      // when
      var actual = reopenedAndPosted(outcome);

      // then
      assertThat(List.of(actual.getCurrentState(), actual.offersRetry(), actual.isSettled(),
        actual.keepsTheAddress(), actual.countsAsOpen(), actual.isReturnable()))
        .isEqualTo(List.of(outcome == PostingOutcome.POSTED
          ? ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED
          : ExtraDeposit.Status.DEPOSIT_POSTING_FAILED, outcome == PostingOutcome.REFUSED, true, false, false,
          false));
    }

    @Test
    void shouldOfferARetryWhileTheReopenedPostingAwaitsItsResult() {
      // given
      var ordered = reopened().ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.event()).isEqualTo(depositPosting(PREFIX + ":DEPOSIT:1"));
    }

    @Test
    void shouldRequestTheRefusedReopenedPostingAgainUnderTheNextReference() {
      // given
      var ordered = reopenedAndPosted(PostingOutcome.REFUSED).ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(List.of(actual.deposit().getCurrentState(), actual.event())).isEqualTo(List.of(
        ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED, depositPosting(PREFIX + ":DEPOSIT:2")));
    }

    static Stream<ExtraDepositOrder> ordersRefusedOnAReopenedRecord() {
      return Stream.of(new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, "reopened-return", SOME_REFUND_ADDRESS,
        "Return it", OPERATOR, ETH_FEE, SOME_DEPOSIT_TIME, false),
        new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, "reopened-close", null, "Close it", OPERATOR, null,
          SOME_DEPOSIT_TIME, false));
    }

    @ParameterizedTest
    @MethodSource("ordersRefusedOnAReopenedRecord")
    void shouldRefuseAReturnOrACloseOfAReopenedRecord(ExtraDepositOrder order) {
      // given
      var reopened = reopenedAndPosted(PostingOutcome.POSTED);

      // when / then
      assertThatThrownBy(() -> reopened.ordered(order, true))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class)
        .hasMessage("Extra deposit %s takes no %s order in status DEPOSIT_POSTING_COMPLETED"
          .formatted(reopened.publicId(), order.kind()));
    }

    @Test
    void shouldDropARecordClosedWhileConfirmingWithNoPosting() {
      // given
      var closed = closedConfirming();
      var dropped = closed.toBuilder().droppedAt(SOME_DEPOSIT_CLOCK.instant()).build();

      // when
      var actual = run(closed, closed.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(dropped, ExtraDeposit.Status.DROPPED,
        "The custody vendor reports the transfer dropped", UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK), null)));
    }

    @Test
    void shouldDropAReopenedRecordWhosePostingWasRefused() {
      // given
      var refused = reopenedAndPosted(PostingOutcome.REFUSED);

      // when
      var actual = last(refused, refused.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(List.of(actual.getCurrentState(), actual.isReportedDropped(), actual.offersRetry()))
        .isEqualTo(List.of(ExtraDeposit.Status.DROPPED, true, false));
    }

    static Stream<ExtraDeposit> reopenedRecordsWhoseDropIsOnlyRecorded() {
      return Stream.of(reopened(), reopenedAndPosted(PostingOutcome.POSTED));
    }

    @ParameterizedTest
    @MethodSource("reopenedRecordsWhoseDropIsOnlyRecorded")
    void shouldOnlyRecordTheDropOfAReopenedRecord(ExtraDeposit deposit) {
      // when
      var actual = run(deposit, deposit.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(deposit.toBuilder()
        .droppedAt(SOME_DEPOSIT_CLOCK.instant()).build(), null)));
    }

    @Test
    void shouldDropAReopenedAndDroppedRecordOnceItsPostingIsRefused() {
      // given
      var dropped = last(reopened(), reopened().droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(dropped, dropped.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK)).stream().map(change -> change.deposit().getCurrentState()).toList();

      // then
      assertThat(actual).isEqualTo(List.of(ExtraDeposit.Status.DEPOSIT_POSTING_FAILED, ExtraDeposit.Status.DROPPED));
    }

    private static ExtraDeposit closedConfirming() {
      var ordered = confirming().ordered(closeOrder(), true);
      return last(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit closed() {
      var ordered = posted().ordered(closeOrder(), false);
      return last(ordered, ordered.dueSteps(null, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit reopened() {
      var closed = closedConfirming();
      return last(closed, closed.reportedSteps(wrongAssetSeen(12), SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit reopenedAndPosted(PostingOutcome outcome) {
      var reopened = reopened();
      return last(reopened, reopened.postedSteps(PREFIX + ":DEPOSIT:1", outcome, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDepositPostingRequested depositPosting(String reference) {
      var amount = confirming().amount();
      return new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, reference, ExtraDeposit.DEPOSIT_RECEIVED, List.of(
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, amount),
        new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, amount)));
    }
  }

  @Nested
  class WhenDropped {

    @Test
    void shouldSettleADepositDroppedWhileConfirming() {
      // given
      var deposit = confirming();
      var dropped = withStatus(deposit.toBuilder().droppedAt(SOME_DEPOSIT_TIME).build(), ExtraDeposit.Status.DROPPED,
        "The custody vendor reports the transfer dropped", UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK);

      // when
      var actual = run(deposit, deposit.droppedSteps(SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(dropped, null)));
      assertThat(dropped.isSettled()).isTrue();
    }

    @Test
    void shouldReverseThePostingOfADepositDroppedAfterIt() {
      // given
      var deposit = posted();
      var marked = last(deposit, deposit.droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(marked, marked.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(List.of(new ExtraDepositChange(withStatus(marked,
        ExtraDeposit.Status.DROP_POSTING_TRIGGERED, "The custody vendor reports the transfer dropped",
        UserDetails.SYSTEM_USER, SOME_DEPOSIT_CLOCK),
        new ExtraDepositPostingRequested(SOME_EXCHANGE_ID,
          PREFIX + ":DROPPED:1", ExtraDeposit.DEPOSIT_DROPPED, List.of(
            new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, eth("1.25")),
            new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, eth("1.25")))))));
      assertThat(marked.isReturnable()).isFalse();
    }

    @Test
    void shouldRecordADropOnce() {
      // given
      var marked = last(posted(), posted().droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = marked.droppedSteps(SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldDropAConfirmedDepositBeforeItsPosting() {
      // given
      var confirmed = withStatus(confirming().toBuilder().confirmations(12).droppedAt(SOME_DEPOSIT_TIME).build(),
        ExtraDeposit.Status.CONFIRMED);

      // when
      var actual = last(confirmed, confirmed.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.DROPPED);
    }

    @Test
    void shouldWaitForARetryOfARefusedReversal() {
      // given
      var marked = last(posted(), posted().droppedSteps(SOME_DEPOSIT_CLOCK));
      var triggered = last(marked, marked.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(triggered, triggered.postedSteps(PREFIX + ":DROPPED:1", PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.isSettled()).isFalse();
      assertThat(actual.offersRetry()).isTrue();
    }
  }

  @Nested
  class Settled {

    @ParameterizedTest
    @EnumSource(value = ExtraDeposit.Status.class, names = {"DROPPED", "DROP_POSTING_COMPLETED",
      "RETURN_POSTING_COMPLETED", "CLOSED", "HOLDING_REFUND_POSTING_COMPLETED", "NOTHING_TO_REFUND"})
    void shouldBeSettledOnlyInItsFinalStatuses(ExtraDeposit.Status status) {
      // when
      var actual = withStatus(confirming(), status).isSettled();

      // then
      assertThat(actual).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ExtraDeposit.Status.class, names = {"DROPPED", "DROP_POSTING_COMPLETED",
      "RETURN_POSTING_COMPLETED", "CLOSED", "HOLDING_REFUND_POSTING_COMPLETED", "NOTHING_TO_REFUND",
      "HOLDING_POSTING_COMPLETED", "HOLDING_POSTING_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldCountAsOpenInEveryOtherStatus(ExtraDeposit.Status status) {
      // when
      var actual = withStatus(confirming(), status).countsAsOpen();

      // then
      assertThat(actual).isTrue();
    }
  }

  @Nested
  class HoldingWallet {

    private static final CryptoAmount BTC_FEE = cryptoAmount("0.0001", Asset.BTC);
    private static final CryptoAmount AMOUNT = cryptoAmount("0.3", Asset.BTC);
    private static final Clock WAKE = Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofDays(7));

    private static ExtraDeposit waiting() {
      var screened = CooldownRecord.screened(AMOUNT);
      return last(screened, screened.dueSteps(null, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit woken(ExtraDeposit deposit, RefundFeeQuote fee) {
      return last(deposit, deposit.holdingMoveSteps(null, fee, WAKE));
    }

    private static ExtraDeposit moveFailed() {
      return woken(waiting(), RefundFeeQuote.REFUSED);
    }

    private static ExtraDeposit inTheHoldingWallet() {
      var triggered = woken(waiting(), RefundFeeQuote.of(BTC_FEE));
      var sent = last(triggered, triggered.transferSteps(PREFIX + ":HOLD:1",
        new TransferResult(TransferOutcome.COMPLETED, "move-hash", null), WAKE));
      return last(sent, sent.postedSteps(PREFIX + ":HELD:1", PostingOutcome.POSTED, WAKE));
    }

    private static ExtraDeposit claimed(ExtraDeposit moved, int screening, RefundFeeQuote fee) {
      var asked = last(moved, moved.dueSteps(SOME_REFUND_ADDRESS, WAKE));
      return last(asked, asked.screenedSteps(PREFIX + ":ADDRESS:" + screening, ScreeningDecision.PROCEED,
        SOME_REFUND_ADDRESS, fee, WAKE));
    }

    private static ExtraDeposit carriedOut(ExtraDeposit deposit, ExtraDepositOrder order) {
      var ordered = deposit.ordered(order, false);
      return last(ordered, ordered.dueSteps(null, WAKE));
    }

    @Test
    void shouldRecordWhenTheWaitForAnAddressBegan() {
      // when
      var actual = waiting();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_ADDRESS_MISSING);
      assertThat(actual.awaitingAddressSince()).isEqualTo(SOME_DEPOSIT_CLOCK.instant().truncatedTo(ChronoUnit.MICROS));
      assertThat(actual.holdingMoveDueAt(Duration.ofDays(7))).contains(WAKE.instant().truncatedTo(ChronoUnit.MICROS));
      assertThat(actual.refundPending()).isTrue();
    }

    @Test
    void shouldWaitAgainForAnAddressWhenAFailedMoveIsRetried() {
      // when
      var actual = carriedOut(moveFailed(), retryOrder());

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_ADDRESS_MISSING);
      assertThat(actual.holdingMoveDueAt(Duration.ofDays(7)).orElseThrow()).isBeforeOrEqualTo(WAKE.instant());
    }

    @Test
    void shouldCloseAFailedMoveOnTheOperatorsOrder() {
      // when
      var actual = carriedOut(moveFailed(), closeOrder());

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.CLOSED);
      assertThat(actual.isSettled()).isTrue();
    }

    @Test
    void shouldRefuseAReturnOrderOnceTheDepositIsInTheHoldingWallet() {
      // given
      var moved = inTheHoldingWallet();

      // when / then
      assertThat(moved.isReturnable()).isFalse();
      assertThatThrownBy(() -> moved.ordered(returnOrder(null), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThatThrownBy(() -> moved.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
    }

    @Test
    void shouldStayTriggeredAndOfferARetryWhenTheMoveTimesOut() {
      // given
      var triggered = woken(waiting(), RefundFeeQuote.of(BTC_FEE));

      // when
      var actual = triggered.timedOut(PREFIX + ":HOLD:1").deposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_MOVE_TRIGGERED);
      assertThat(actual.delayed()).isTrue();
      assertThat(actual.offersRetry()).isTrue();
    }

    @Test
    void shouldReturnToTheHoldingWalletWhenAFailedClaimIsRetried() {
      // given
      var claimed = claimed(inTheHoldingWallet(), 1, RefundFeeQuote.of(BTC_FEE));
      var failed = last(claimed, claimed.transferSteps(PREFIX + ":CLAIM:1",
        new TransferResult(TransferOutcome.FAILED, null, null), WAKE));

      // when
      var actual = carriedOut(failed, retryOrder());

      // then
      assertThat(failed.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_REFUND_FAILED);
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED);
    }

    @Test
    void shouldScreenAgainBeforeTheRetriedClaimUnderTheNextNumbers() {
      // given
      var claimed = claimed(inTheHoldingWallet(), 1, RefundFeeQuote.of(BTC_FEE));
      var failed = last(claimed, claimed.transferSteps(PREFIX + ":CLAIM:1",
        new TransferResult(TransferOutcome.FAILED, null, null), WAKE));
      var retried = carriedOut(failed, retryOrder());
      var asked = run(retried, retried.dueSteps(SOME_REFUND_ADDRESS, WAKE)).getLast();

      // when
      var actual = last(asked.deposit(), asked.deposit().screenedSteps(PREFIX + ":ADDRESS:2",
        ScreeningDecision.PROCEED, SOME_REFUND_ADDRESS, RefundFeeQuote.of(BTC_FEE), WAKE));

      // then
      assertThat(asked.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:2",
        Asset.BTC, SOME_REFUND_ADDRESS));
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED);
      assertThat(actual.awaitedReference()).contains(PREFIX + ":CLAIM:2");
    }

    @Test
    void shouldReverseAFailedMoveWhenTheDepositIsDropped() {
      // given
      var dropped = last(moveFailed(), moveFailed().droppedSteps(WAKE));

      // when
      var actual = last(dropped, dropped.dueSteps(null, WAKE));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
    }

    @Test
    void shouldOnlyRecordADropOnceTheMoveWasRequested() {
      // given
      var moved = inTheHoldingWallet();

      // when
      var actual = last(moved, moved.droppedSteps(WAKE));

      // then
      assertThat(actual.droppedAt()).isNotNull();
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED);
      assertThat(actual.dueSteps(null, WAKE)).isEmpty();
    }

    @Test
    void shouldNotClaimBeforeTheMovePostingIsRecorded() {
      // given
      var triggered = woken(waiting(), RefundFeeQuote.of(BTC_FEE));
      var sent = last(triggered, triggered.transferSteps(PREFIX + ":HOLD:1",
        new TransferResult(TransferOutcome.COMPLETED, "move-hash", null), WAKE));
      var refused = last(sent, sent.postedSteps(PREFIX + ":HELD:1", PostingOutcome.REFUSED, WAKE));

      // when
      var actual = refused.dueSteps(SOME_REFUND_ADDRESS, WAKE);

      // then
      assertThat(refused.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_POSTING_FAILED);
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldNotAskForAnAddressOnceTheMoveFailed() {
      // given
      var failed = moveFailed();

      // when
      var actual = failed.laterDepositState(false, false);

      // then
      assertThat(actual).contains(LaterDepositState.REFUNDING);
    }

    @Test
    void shouldNotAskForAnAddressWhileAnOperatorOrderIsPending() {
      // given
      var ordered = waiting().ordered(returnOrder(BTC_FEE), false);

      // when
      var actual = ordered.laterDepositState(false, false);

      // then
      assertThat(actual).contains(LaterDepositState.REFUNDING);
    }

    @Test
    void shouldSettleAsNothingToRefundWhenTheClaimCannotPayItsFee() {
      // given
      var moved = inTheHoldingWallet();

      // when
      var actual = claimed(moved, 1, RefundFeeQuote.of(AMOUNT));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.NOTHING_TO_REFUND);
      assertThat(actual.laterDepositState(true, false)).contains(LaterDepositState.NOTHING_TO_REFUND);
    }
  }

  @Nested
  class StateMachineTable {

    private static final Set<StateMachine.Transition<ExtraDeposit.Status>> LISTED = Set.of(
      transition(ExtraDeposit.Status.CONFIRMING, ExtraDeposit.Status.CONFIRMED),
      transition(ExtraDeposit.Status.CONFIRMING, ExtraDeposit.Status.DROPPED),
      transition(ExtraDeposit.Status.CONFIRMING, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.CONFIRMED, ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.CONFIRMED, ExtraDeposit.Status.DROPPED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED, ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED, ExtraDeposit.Status.DEPOSIT_POSTING_FAILED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_FAILED, ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_FAILED, ExtraDeposit.Status.DROPPED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.RETURN_TRIGGERED, ExtraDeposit.Status.RETURN_COMPLETED),
      transition(ExtraDeposit.Status.RETURN_TRIGGERED, ExtraDeposit.Status.RETURN_FAILED),
      transition(ExtraDeposit.Status.RETURN_COMPLETED, ExtraDeposit.Status.RETURN_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_POSTING_TRIGGERED, ExtraDeposit.Status.RETURN_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.RETURN_POSTING_TRIGGERED, ExtraDeposit.Status.RETURN_POSTING_FAILED),
      transition(ExtraDeposit.Status.RETURN_POSTING_FAILED, ExtraDeposit.Status.RETURN_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FAILED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FAILED, ExtraDeposit.Status.RETURN_FEE_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FAILED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FAILED, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_TRIGGERED, ExtraDeposit.Status.RETURN_FEE_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_TRIGGERED, ExtraDeposit.Status.RETURN_FEE_POSTING_FAILED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_COMPLETED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_COMPLETED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_COMPLETED, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.RETURN_FEE_POSTING_FAILED, ExtraDeposit.Status.RETURN_FEE_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.DROP_POSTING_TRIGGERED, ExtraDeposit.Status.DROP_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.DROP_POSTING_TRIGGERED, ExtraDeposit.Status.DROP_POSTING_FAILED),
      transition(ExtraDeposit.Status.DROP_POSTING_FAILED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED, ExtraDeposit.Status.SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_TRIGGERED, ExtraDeposit.Status.SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_TRIGGERED, ExtraDeposit.Status.SCREENING_COMPLETED),
      transition(ExtraDeposit.Status.SCREENING_TRIGGERED, ExtraDeposit.Status.SCREENING_HELD),
      transition(ExtraDeposit.Status.SCREENING_TRIGGERED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_COMPLETED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_COMPLETED, ExtraDeposit.Status.REFUND_ADDRESS_MISSING),
      transition(ExtraDeposit.Status.SCREENING_COMPLETED, ExtraDeposit.Status.REFUND_UNAVAILABLE),
      transition(ExtraDeposit.Status.SCREENING_COMPLETED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_HELD, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.REFUND_UNAVAILABLE, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_UNAVAILABLE, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_UNAVAILABLE, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.SCREENING_HELD, ExtraDeposit.Status.SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_HELD, ExtraDeposit.Status.KEPT),
      transition(ExtraDeposit.Status.SCREENING_HELD, ExtraDeposit.Status.REFUND_DECIDED),
      transition(ExtraDeposit.Status.KEPT, ExtraDeposit.Status.REFUND_DECIDED),
      transition(ExtraDeposit.Status.KEPT, ExtraDeposit.Status.SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.KEPT, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_DECIDED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_DECIDED, ExtraDeposit.Status.REFUND_ADDRESS_MISSING),
      transition(ExtraDeposit.Status.REFUND_DECIDED, ExtraDeposit.Status.REFUND_UNAVAILABLE),
      transition(ExtraDeposit.Status.REFUND_DECIDED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.REFUND_UNAVAILABLE),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.HOLDING_MOVE_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.HOLDING_MOVE_FAILED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.NOTHING_TO_REFUND),
      transition(ExtraDeposit.Status.HOLDING_MOVE_TRIGGERED, ExtraDeposit.Status.HOLDING_MOVE_COMPLETED),
      transition(ExtraDeposit.Status.HOLDING_MOVE_TRIGGERED, ExtraDeposit.Status.HOLDING_MOVE_FAILED),
      transition(ExtraDeposit.Status.HOLDING_MOVE_FAILED, ExtraDeposit.Status.REFUND_ADDRESS_MISSING),
      transition(ExtraDeposit.Status.HOLDING_MOVE_FAILED, ExtraDeposit.Status.CLOSED),
      transition(ExtraDeposit.Status.CLOSED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.CLOSED, ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.CLOSED, ExtraDeposit.Status.DROPPED),
      transition(ExtraDeposit.Status.HOLDING_MOVE_FAILED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_MOVE_COMPLETED, ExtraDeposit.Status.HOLDING_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_TRIGGERED, ExtraDeposit.Status.HOLDING_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_TRIGGERED, ExtraDeposit.Status.HOLDING_POSTING_FAILED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_FAILED, ExtraDeposit.Status.HOLDING_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED, ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED, ExtraDeposit.Status.NOTHING_TO_REFUND),
      transition(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED, ExtraDeposit.Status.HOLDING_REFUND_FAILED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED, ExtraDeposit.Status.HOLDING_REFUND_COMPLETED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED, ExtraDeposit.Status.HOLDING_REFUND_FAILED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_FAILED, ExtraDeposit.Status.HOLDING_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_COMPLETED, ExtraDeposit.Status.HOLDING_REFUND_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_POSTING_TRIGGERED,
        ExtraDeposit.Status.HOLDING_REFUND_POSTING_COMPLETED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_POSTING_TRIGGERED,
        ExtraDeposit.Status.HOLDING_REFUND_POSTING_FAILED),
      transition(ExtraDeposit.Status.HOLDING_REFUND_POSTING_FAILED,
        ExtraDeposit.Status.HOLDING_REFUND_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.SCREENING_COMPLETED, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_DECIDED, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_ADDRESS_MISSING, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED, ExtraDeposit.Status.REFUND_SCREENING_COMPLETED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED, ExtraDeposit.Status.REFUND_SCREENING_FAILED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_FAILED, ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_FAILED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.RETURN_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.REFUND_UNAVAILABLE),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.HOLDING_REFUND_FAILED),
      transition(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.NOTHING_TO_REFUND));

    private static StateMachine.Transition<ExtraDeposit.Status> transition(ExtraDeposit.Status from,
      ExtraDeposit.Status to) {
      return new StateMachine.Transition<>(from, to);
    }

    @Test
    void shouldListExactlyTheAllowedStatusChanges() {
      // when
      var actual = ExtraDeposit.STATE_MACHINE.transitions();

      // then
      assertThat(actual).isEqualTo(LISTED);
    }

    @Test
    void shouldRefuseEveryStatusChangeNotListed() {
      // given
      var notListed = new ArrayList<StateMachine.Transition<ExtraDeposit.Status>>();
      for (var from : ExtraDeposit.Status.values()) {
        for (var to : ExtraDeposit.Status.values()) {
          var candidate = transition(from, to);
          if (!LISTED.contains(candidate)) {
            notListed.add(candidate);
          }
        }
      }

      // when
      var refused = notListed.stream().filter(candidate -> refuses(withStatus(returnTriggered(), candidate.from()),
        candidate.to())).toList();

      // then
      assertThat(refused).isEqualTo(notListed);
    }

    @Test
    void shouldNameTheDepositAndBothStatusesWhenRefusing() {
      // given
      var deposit = confirming();

      // when / then
      assertThatThrownBy(() -> ExtraDeposit.STATE_MACHINE.getTransitionAction(deposit,
        ExtraDeposit.Status.RETURN_TRIGGERED))
        .isInstanceOf(ExtraDepositStateMachineException.class)
        .hasMessage("Extra deposit %s cannot move from CONFIRMING to RETURN_TRIGGERED".formatted(deposit.publicId()));
    }

    private static boolean refuses(ExtraDeposit deposit, ExtraDeposit.Status to) {
      try {
        ExtraDeposit.STATE_MACHINE.getTransitionAction(deposit, to);
        return false;
      } catch (ExtraDepositStateMachineException e) {
        return true;
      }
    }
  }

  @Test
  void shouldRefuseANonPositiveAmount() {
    // given
    var deposit = confirming();

    // when / then
    assertThatThrownBy(() -> deposit.toBuilder().amount(eth("0")).build())
      .isInstanceOf(IllegalArgumentException.class);
    assertThat(UUID.fromString(deposit.publicId().toString())).isEqualTo(deposit.publicId());
  }

  @Nested
  class CooldownRecord {

    private static ExtraDeposit opened(CryptoAmount amount) {
      var seen = new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, amount, 12);
      return ExtraDeposit.firstSeen(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, seen, ExtraDeposit.Kind.COOLDOWN,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK);
    }

    private static final String REFUND_SCREENING_1 = PREFIX + ":ADDRESS:1";

    private static ExtraDeposit refundScreening(CryptoAmount amount) {
      return due(screened(amount));
    }

    private static ExtraDeposit refundScreened(ExtraDeposit deposit, ScreeningDecision decision, RefundFeeQuote fee) {
      return last(deposit, deposit.screenedSteps(REFUND_SCREENING_1, decision, SOME_REFUND_ADDRESS, fee,
        SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit due(ExtraDeposit deposit) {
      return last(deposit, deposit.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit posted(CryptoAmount amount) {
      var triggered = due(opened(amount));
      return last(triggered, triggered.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit screening(CryptoAmount amount) {
      return due(posted(amount));
    }

    private static ExtraDeposit screened(CryptoAmount amount) {
      var asked = screening(amount);
      return last(asked, asked.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.PROCEED, null,
        RefundFeeQuote.NOT_READ, SOME_DEPOSIT_CLOCK));
    }

    private static final String REVIEW_KEY = "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c";

    private static ExtraDeposit held(CryptoAmount amount) {
      var asked = screening(amount);
      return last(asked, asked.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD, null,
        RefundFeeQuote.NOT_READ, SOME_DEPOSIT_CLOCK));
    }

    private static CooldownReviewAction review(CooldownReviewAction.Kind kind, String key, @Nullable String reference,
      boolean rescreened) {
      return new CooldownReviewAction(kind, key, "Checked by compliance", OPERATOR, reference, rescreened, null,
        SOME_DEPOSIT_TIME);
    }

    private static CooldownReviewAction review(CooldownReviewAction.Kind kind, boolean rescreened) {
      return review(kind, REVIEW_KEY, PREFIX + ":SCREENING:1", rescreened);
    }

    private static CooldownReviewAction report(String key) {
      return new CooldownReviewAction(CooldownReviewAction.Kind.REPORT, key, "Report filed", OPERATOR, null, false,
        SOME_DEPOSIT_TIME, SOME_DEPOSIT_TIME);
    }

    private static List<ExtraDepositChange> reviewed(ExtraDeposit deposit, CooldownReviewAction action) {
      return run(deposit, deposit.reviewedSteps(action, SOME_DEPOSIT_CLOCK));
    }

    private static ExtraDeposit kept(CryptoAmount amount) {
      return reviewed(held(amount), review(CooldownReviewAction.Kind.KEEP, false)).getLast().deposit();
    }

    @Test
    void shouldNeitherRestartTheCooldownNorListACooldownRecordClosedWhileConfirming() {
      // given
      var seen = new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, cryptoAmount("0.3", Asset.BTC), 0);
      var ordered = ExtraDeposit.firstSeen(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, seen, ExtraDeposit.Kind.COOLDOWN,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK).ordered(closeOrder(), true);
      var closed = last(ordered, ordered.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK));
      var reopened = last(closed, closed.reportedSteps(new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH,
        cryptoAmount("0.3", Asset.BTC), 12), SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(reopened, reopened.postedSteps(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(List.of(closed.restartsTheCooldown(), closed.keepsTheAddress(), actual.restartsTheCooldown(),
        actual.keepsTheAddress(), actual.underReview(), actual.isReturnable(), actual.laterDepositState(true, false)))
        .isEqualTo(List.of(false, false, false, false, false, false, Optional.empty()));
      assertThat(actual.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).isEmpty();
    }

    @Test
    void shouldPutAHeldDepositUnderReviewUntilItSettles() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThat(screening(cryptoAmount("0.3", Asset.BTC)).underReview()).isFalse();
      assertThat(screened(cryptoAmount("0.3", Asset.BTC)).underReview()).isFalse();
      assertThat(held.underReview()).isTrue();
      assertThat(held.countsAsOpen()).isFalse();
      assertThat(held.awaitsReview()).isTrue();
      assertThat(withStatus(held, ExtraDeposit.Status.RETURN_POSTING_COMPLETED).underReview()).isFalse();
    }

    @Test
    void shouldDecideARefundOfAHeldDepositWithoutScreeningAgain() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));
      var action = review(CooldownReviewAction.Kind.REFUND, false);

      // when
      var actual = reviewed(held, action).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
      assertThat(actual.event()).isNull();
      assertThat(actual.deposit().reviewActions()).containsExactly(action);
      assertThat(actual.deposit().statusHistory().getLast().changedBy()).isEqualTo(new UserDetails(OPERATOR));
      assertThat(actual.deposit().underReview()).isTrue();
    }

    @Test
    void shouldRefundADecidedDepositToTheRefundAddressLessTheFee() {
      // given
      var decided = reviewed(held(cryptoAmount("0.3", Asset.BTC)), review(CooldownReviewAction.Kind.REFUND, false))
        .getLast().deposit();

      // when
      var actual = refundScreened(due(decided), ScreeningDecision.PROCEED,
        RefundFeeQuote.of(cryptoAmount("0.0001", Asset.BTC)));

      // then
      var refund = Objects.requireNonNull(actual.depositReturn());
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_TRIGGERED);
      assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(refund.amount()).isEqualTo(cryptoAmount("0.2999", Asset.BTC));
    }

    @Test
    void shouldScreenAgainUnderTheNextNumberOnARefundOfAnUnavailableHold() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = reviewed(held, review(CooldownReviewAction.Kind.REFUND, true)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_TRIGGERED);
      assertThat(actual.deposit().awaitedReference()).contains(PREFIX + ":SCREENING:2");
      assertThat(actual.event()).isEqualTo(new DepositScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":SCREENING:2",
        SOME_DEPOSIT_ADDRESS, EXTRA_TRANSACTION_HASH, cryptoAmount("0.3", Asset.BTC)));
      assertThat(actual.deposit().underReview()).isTrue();
    }

    @Test
    void shouldScreenAHeldDepositAgainOnARescreen() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = reviewed(held, review(CooldownReviewAction.Kind.RESCREEN, true)).getLast();

      // then
      assertThat(actual.deposit().awaitedReference()).contains(PREFIX + ":SCREENING:2");
      assertThat(actual.event()).isInstanceOf(DepositScreeningRequested.class);
    }

    @Test
    void shouldRefuseARescreenOfAHoldTheVendorAnswered() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> held.reviewedSteps(review(CooldownReviewAction.Kind.RESCREEN, false),
        SOME_DEPOSIT_CLOCK)).isInstanceOf(RescreenNotOfferedException.class);
    }

    @Test
    void shouldRefuseARescreenOfAKeptDeposit() {
      // given
      var kept = kept(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> kept.requireReviewable(CooldownReviewAction.Kind.RESCREEN))
        .isInstanceOf(RescreenNotOfferedException.class);
    }

    @Test
    void shouldReviewTheScreeningThatHeldTheDepositAfterARetriedScreening() {
      // given
      var retried = withStatus(screening(cryptoAmount("0.3", Asset.BTC)), ExtraDeposit.Status.SCREENING_TRIGGERED);

      // when
      var held = last(retried,
        retried.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));

      // then
      assertThat(held.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
      assertThat(held.heldScreeningReference()).contains(PREFIX + ":SCREENING:1");
      assertThat(reviewed(held, review(CooldownReviewAction.Kind.KEEP, false)).getLast().deposit().getCurrentState())
        .isEqualTo(ExtraDeposit.Status.KEPT);
    }

    @Test
    void shouldIgnoreTheDecisionOfAScreeningAskedBeforeTheHold() {
      // given
      var again = reviewed(held(cryptoAmount("0.3", Asset.BTC)), review(CooldownReviewAction.Kind.RESCREEN, true))
        .getLast().deposit();

      // when
      var actual = again.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ,
        SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldApplyTheDecisionOfTheRescreen() {
      // given
      var again = reviewed(held(cryptoAmount("0.3", Asset.BTC)), review(CooldownReviewAction.Kind.REFUND, true))
        .getLast().deposit();

      // when
      var proceeded = last(again,
        again.screenedSteps(PREFIX + ":SCREENING:2", ScreeningDecision.PROCEED, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));
      var heldAgain = last(again,
        again.screenedSteps(PREFIX + ":SCREENING:2", ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));

      // then
      assertThat(proceeded.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_COMPLETED);
      assertThat(heldAgain.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
      assertThat(heldAgain.heldScreeningReference()).contains(PREFIX + ":SCREENING:2");
    }

    @Test
    void shouldKeepAHeldDepositBlocked() {
      // when
      var actual = kept(cryptoAmount("0.3", Asset.BTC));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.KEPT);
      assertThat(actual.keepsTheAddress()).isTrue();
      assertThat(actual.underReview()).isTrue();
      assertThat(actual.isReturnable()).isFalse();
      assertThat(actual.offersRetry()).isFalse();
      assertThat(actual.reportDue()).isTrue();
      assertThat(actual.reportMadeAt()).isEmpty();
      assertThat(actual.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).isEmpty();
      assertThatThrownBy(() -> actual.ordered(returnOrder(null), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThatThrownBy(() -> actual.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThatThrownBy(() -> actual.ordered(retryOrder(), false))
        .isInstanceOf(ExtraDepositRetryNotOfferedException.class);
    }

    @Test
    void shouldRefundAKeptDepositOnALaterDecision() {
      // given
      var kept = kept(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = reviewed(kept, review(CooldownReviewAction.Kind.REFUND, "9b5a4c6d-7e8f-4a9b-8c1d-2e3f4a5b6c7d",
        PREFIX + ":SCREENING:1", false)).getLast().deposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
      assertThat(actual.reportDue()).isTrue();
    }

    @Test
    void shouldRefuseToKeepADepositAlreadyKept() {
      // given
      var kept = kept(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> kept.reviewedSteps(review(CooldownReviewAction.Kind.KEEP,
        "9b5a4c6d-7e8f-4a9b-8c1d-2e3f4a5b6c7d", PREFIX + ":SCREENING:1", false), SOME_DEPOSIT_CLOCK))
        .isInstanceOf(CooldownReviewNotOpenException.class);
    }

    @ParameterizedTest
    @EnumSource(value = CooldownReviewAction.Kind.class, names = {"REFUND", "KEEP"})
    void shouldRefuseADecisionOnADepositNotHeld(CooldownReviewAction.Kind kind) {
      // given
      var asked = screening(cryptoAmount("0.3", Asset.BTC));
      var screened = screened(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> asked.reviewedSteps(review(kind, false), SOME_DEPOSIT_CLOCK))
        .isInstanceOf(CooldownReviewNotOpenException.class);
      assertThatThrownBy(() -> screened.reviewedSteps(review(kind, false), SOME_DEPOSIT_CLOCK))
        .isInstanceOf(CooldownReviewNotOpenException.class);
    }

    @Test
    void shouldRefuseADecisionOnAnIrregularDeposit() {
      // given
      var irregular = withStatus(ExtraDepositTest.posted(), ExtraDeposit.Status.SCREENING_HELD);

      // when / then
      assertThatThrownBy(() -> irregular.requireReviewable(CooldownReviewAction.Kind.REFUND))
        .isInstanceOf(CooldownReviewNotOpenException.class);
    }

    @Test
    void shouldRefuseADecisionOnAnotherScreeningThanTheLatest() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> held.reviewedSteps(review(CooldownReviewAction.Kind.KEEP, REVIEW_KEY,
        PREFIX + ":SCREENING:2", false), SOME_DEPOSIT_CLOCK)).isInstanceOf(ConcurrentChangeException.class);
    }

    @Test
    void shouldRecordWhenTheReportOnAKeptDepositWasMade() {
      // given
      var kept = kept(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = reviewed(kept, report("0c6b5d7e-8f9a-4b0c-9d2e-3f4a5b6c7d8e")).getLast();

      // then
      assertThat(actual.event()).isNull();
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.KEPT);
      assertThat(actual.deposit().reportDue()).isFalse();
      assertThat(actual.deposit().reportMadeAt()).contains(SOME_DEPOSIT_TIME);
      assertThatThrownBy(() -> actual.deposit().requireReviewable(CooldownReviewAction.Kind.REPORT))
        .isInstanceOf(ReportNotDueException.class);
    }

    @Test
    void shouldKeepTheDelayOfAKeptDepositScreenedAgainWhenItsReportIsRecorded() {
      // given
      var again = reviewed(kept(cryptoAmount("0.3", Asset.BTC)), review(CooldownReviewAction.Kind.REFUND,
        "9b5a4c6d-7e8f-4a9b-8c1d-2e3f4a5b6c7d", PREFIX + ":SCREENING:1", true)).getLast().deposit();
      var delayed = again.timedOut(PREFIX + ":SCREENING:2").deposit();

      // when
      var actual = reviewed(delayed, report("0c6b5d7e-8f9a-4b0c-9d2e-3f4a5b6c7d8e")).getLast().deposit();

      // then
      assertThat(delayed.delayed()).isTrue();
      assertThat(actual.delayed()).isTrue();
      assertThat(actual.offersRetry()).isTrue();
      assertThat(actual.reportDue()).isFalse();
    }

    @Test
    void shouldRefuseAReportOfADepositNeverKept() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> held.reviewedSteps(report(REVIEW_KEY), SOME_DEPOSIT_CLOCK))
        .isInstanceOf(ReportNotDueException.class);
    }

    @Test
    void shouldTellAReplayFromAReusedKey() {
      // given
      var kept = kept(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThat(kept.isReplayOf(review(CooldownReviewAction.Kind.KEEP, REVIEW_KEY, null, false))).isTrue();
      assertThat(kept.isReplayOf(review(CooldownReviewAction.Kind.KEEP, "9b5a4c6d-7e8f-4a9b-8c1d-2e3f4a5b6c7d", null,
        false))).isFalse();
      assertThat(kept.usesKey(REVIEW_KEY)).isTrue();
      assertThatThrownBy(() -> kept.isReplayOf(review(CooldownReviewAction.Kind.REFUND, REVIEW_KEY, null, false)))
        .isInstanceOf(IdempotencyException.class);
    }

    @ParameterizedTest
    @EnumSource(value = ExtraDeposit.Status.class, names = {"KEPT", "REFUND_DECIDED"})
    void shouldReverseThePostingOfAReviewedDepositOnADrop(ExtraDeposit.Status status) {
      // given
      var reviewed = withStatus(held(cryptoAmount("0.3", Asset.BTC)), status);
      var dropped = last(reviewed, reviewed.droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(dropped, dropped.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK))
        .getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.deposit().awaitedReference()).contains(PREFIX + ":DROPPED:1");
    }

    @Test
    void shouldKeepTheAddressWithoutOpeningTheOverlay() {
      // when
      var actual = opened(cryptoAmount("0.3", Asset.BTC));

      // then
      assertThat(actual.keepsTheAddress()).isTrue();
      assertThat(actual.countsAsOpen()).isFalse();
    }

    @Test
    void shouldRefuseAReturnOrACloseBeforeAndDuringTheScreening() {
      // given
      var posted = posted(cryptoAmount("0.3", Asset.BTC));
      var asked = screening(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThatThrownBy(() -> posted.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThatThrownBy(() -> asked.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThat(posted.isReturnable()).isFalse();
    }

    @Test
    void shouldScreenAgainUnderTheNextNumberOnARetryAfterATimeout() {
      // given
      var delayed = screening(cryptoAmount("0.3", Asset.BTC)).timedOut(PREFIX + ":SCREENING:1").deposit();
      var ordered = delayed.ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK));

      // then
      var again = actual.getLast();
      assertThat(again.deposit().awaitedReference()).contains(PREFIX + ":SCREENING:2");
      assertThat(again.deposit().delayed()).isFalse();
      assertThat(again.event()).isEqualTo(new DepositScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":SCREENING:2",
        SOME_DEPOSIT_ADDRESS, EXTRA_TRANSACTION_HASH, cryptoAmount("0.3", Asset.BTC)));
    }

    @Test
    void shouldStillApplyAnEarlierRequestsLateDecisionAfterARetry() {
      // given
      var delayed = screening(cryptoAmount("0.3", Asset.BTC)).timedOut(PREFIX + ":SCREENING:1").deposit();
      var ordered = delayed.ordered(retryOrder(), false);
      var again = last(ordered, ordered.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(again,
        again.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
    }

    @Test
    void shouldApplyALateDecisionToADelayedScreening() {
      // given
      var delayed = screening(cryptoAmount("0.3", Asset.BTC)).timedOut(PREFIX + ":SCREENING:1").deposit();

      // when
      var actual = last(delayed,
        delayed.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.PROCEED, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_COMPLETED);
      assertThat(actual.delayed()).isFalse();
    }

    @Test
    void shouldRefuseAReturnWhileHeldByScreening() {
      // given
      var asked = screening(cryptoAmount("0.3", Asset.BTC));
      var held = last(asked,
        asked.screenedSteps(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ,
          SOME_DEPOSIT_CLOCK));

      // when / then
      assertThatThrownBy(() -> held.ordered(returnOrder(null), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      assertThatThrownBy(() -> held.ordered(closeOrder(), false))
        .isInstanceOf(ExtraDepositNotActionableException.class);
    }

    @Test
    void shouldIgnoreADecisionOnceScreened() {
      // when
      var actual = screened(cryptoAmount("0.3", Asset.BTC)).screenedSteps(PREFIX + ":SCREENING:1",
        ScreeningDecision.HOLD, null, RefundFeeQuote.NOT_READ, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldAskForTheFeeOfABtcRefundOnlyOnAProceedForTheAddressScreened() {
      // given
      var screening = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when / then
      assertThat(List.of(
        screening.needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.PROCEED, SOME_REFUND_ADDRESS),
        screening.needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.REFUSE, SOME_REFUND_ADDRESS),
        screening.needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.PROCEED, "bc1qother"),
        screening.needsRefundFeeOn(PREFIX + ":ADDRESS:2", ScreeningDecision.PROCEED, SOME_REFUND_ADDRESS),
        screened(cryptoAmount("0.3", Asset.BTC)).needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.PROCEED,
          SOME_REFUND_ADDRESS)))
        .isEqualTo(List.of(true, false, false, false, false));
      assertThatThrownBy(() -> refundScreened(screening, ScreeningDecision.PROCEED, RefundFeeQuote.NOT_READ))
        .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldRefundAStablecoinWholeWithNoFee() {
      // given
      var screening = refundScreening(cryptoAmount("50", Asset.USDT));

      // when
      var actual = refundScreened(screening, ScreeningDecision.PROCEED, RefundFeeQuote.NOT_READ);

      // then
      var refund = Objects.requireNonNull(actual.depositReturn());
      assertThat(screening.needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.PROCEED, SOME_REFUND_ADDRESS))
        .isFalse();
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_TRIGGERED);
      assertThat(refund.amount()).isEqualTo(cryptoAmount("50", Asset.USDT));
      assertThat(refund.withheld()).isEqualTo(cryptoAmount("0", Asset.USDT));
      assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    }

    @Test
    void shouldNotScreenADepositBelowTheMinimum() {
      // given
      var posted = posted(cryptoAmount("0.0001", Asset.BTC));

      // when
      var actual = posted.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
      assertThat(posted.keepsTheAddress()).isFalse();
      assertThat(posted.isReturnable()).isTrue();
    }

    @Test
    void shouldScreenTheRefundAddressBeforeRefundingAScreenedDeposit() {
      // given
      var screened = screened(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = run(screened, screened.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(actual.deposit().awaitedReference()).contains(REFUND_SCREENING_1);
      assertThat(actual.deposit().depositReturn()).isNull();
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, REFUND_SCREENING_1,
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldScreenTheRefundAddressBeforeRefundingADecidedDeposit() {
      // given
      var held = held(cryptoAmount("0.3", Asset.BTC));
      var decided = reviewed(held, review(CooldownReviewAction.Kind.REFUND, false)).getLast().deposit();

      // when
      var actual = run(decided, decided.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(decided.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, REFUND_SCREENING_1,
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldWaitForAnAddressAndScreenItOnceItArrives() {
      // given
      var screened = screened(cryptoAmount("0.3", Asset.BTC));
      var missing = last(screened, screened.dueSteps(null, SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(missing, missing.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(missing.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_ADDRESS_MISSING);
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, REFUND_SCREENING_1,
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldScreenAgainUnderTheNextNumberWhenAnotherAddressIsOnFile() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = run(asked, asked.dueSteps(OTHER_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().awaitedReference()).contains(PREFIX + ":ADDRESS:2");
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:2",
        Asset.BTC, OTHER_REFUND_ADDRESS));
    }

    @Test
    void shouldNotScreenTheSameAddressTwice() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = asked.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefundOnceTheRefundAddressIsScreened() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = run(asked, asked.screenedSteps(REFUND_SCREENING_1, ScreeningDecision.PROCEED,
        SOME_REFUND_ADDRESS, RefundFeeQuote.of(cryptoAmount("0.0001", Asset.BTC)), SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).extracting(change -> change.deposit().getCurrentState())
        .containsExactly(ExtraDeposit.Status.REFUND_SCREENING_COMPLETED, ExtraDeposit.Status.RETURN_TRIGGERED);
      var refund = Objects.requireNonNull(actual.getLast().deposit().depositReturn());
      assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(refund.amount()).isEqualTo(cryptoAmount("0.2999", Asset.BTC));
      assertThat(actual.getLast().deposit().refundScreening()).extracting(RefundScreening::decision)
        .isEqualTo(ScreeningDecision.PROCEED);
    }

    @Test
    void shouldStopWithoutARefundWhenNoFeeBelowTheAmountIsKnown() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = refundScreened(asked, ScreeningDecision.PROCEED, RefundFeeQuote.REFUSED);

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_UNAVAILABLE);
      assertThat(actual.depositReturn()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldStopForAnOperatorWithNothingSentOnAnyOtherDecision(ScreeningDecision decision) {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = run(asked, asked.screenedSteps(REFUND_SCREENING_1, decision, SOME_REFUND_ADDRESS,
        RefundFeeQuote.NOT_READ, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_FAILED);
      assertThat(actual.event()).isNull();
      assertThat(actual.deposit().depositReturn()).isNull();
      assertThat(actual.deposit().offersRetry()).isTrue();
      assertThat(actual.deposit().refundScreeningStopped()).isTrue();
    }

    @Test
    void shouldIgnoreADecisionForAnotherAddressThanTheOneScreened() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));

      // when
      var actual = asked.screenedSteps(REFUND_SCREENING_1, ScreeningDecision.PROCEED, OTHER_REFUND_ADDRESS,
        RefundFeeQuote.of(cryptoAmount("0.0001", Asset.BTC)), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
      assertThat(asked.needsRefundFeeOn(REFUND_SCREENING_1, ScreeningDecision.PROCEED, OTHER_REFUND_ADDRESS))
        .isFalse();
    }

    @Test
    void shouldIgnoreTheDecisionOfAnEarlierScreening() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var again = last(asked, asked.dueSteps(OTHER_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = again.screenedSteps(REFUND_SCREENING_1, ScreeningDecision.PROCEED, OTHER_REFUND_ADDRESS,
        RefundFeeQuote.of(cryptoAmount("0.0001", Asset.BTC)), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldScreenAgainUnderTheNextNumberOnARetryOfAStoppedRefund() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var refused = refundScreened(asked, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);
      var ordered = refused.ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:2",
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldScreenAnotherAddressGivenForAStoppedRefund() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var refused = refundScreened(asked, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);

      // when
      var actual = run(refused, refused.dueSteps(OTHER_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.event()).isEqualTo(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:2",
        Asset.BTC, OTHER_REFUND_ADDRESS));
    }

    @Test
    void shouldOfferARetryOfTheRefundScreeningOnlyOnceItTimedOut() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var delayed = asked.timedOut(REFUND_SCREENING_1).deposit();
      var ordered = delayed.ordered(retryOrder(), false);

      // when
      var actual = run(ordered, ordered.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(asked.offersRetry()).isFalse();
      assertThat(delayed.offersRetry()).isTrue();
      assertThat(actual.deposit().awaitedReference()).contains(PREFIX + ":ADDRESS:2");
      assertThat(actual.deposit().delayed()).isFalse();
    }

    @Test
    void shouldApplyALateDecisionToADelayedRefundScreening() {
      // given
      var delayed = refundScreening(cryptoAmount("0.3", Asset.BTC)).timedOut(REFUND_SCREENING_1).deposit();

      // when
      var actual = refundScreened(delayed, ScreeningDecision.PROCEED,
        RefundFeeQuote.of(cryptoAmount("0.0001", Asset.BTC)));

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_TRIGGERED);
    }

    @Test
    void shouldRefuseAReturnOrACloseDuringTheRefundScreening() {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var refused = refundScreened(asked, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);

      // when / then
      for (var deposit : List.of(asked, refused)) {
        assertThatThrownBy(() -> deposit.ordered(returnOrder(null), false))
          .isInstanceOf(ExtraDepositNotActionableException.class);
        assertThatThrownBy(() -> deposit.ordered(closeOrder(), true))
          .isInstanceOf(ExtraDepositNotActionableException.class);
      }
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"PROCEED", "REFUSE"})
    void shouldReverseThePostingOfADepositDroppedDuringTheRefundScreening(ScreeningDecision decision) {
      // given
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      var stage = decision == ScreeningDecision.PROCEED
        ? asked
        : refundScreened(asked, decision, RefundFeeQuote.NOT_READ);
      var dropped = last(stage, stage.droppedSteps(SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(dropped, dropped.dueSteps(SOME_REFUND_ADDRESS, SOME_DEPOSIT_CLOCK)).getLast();

      // then
      assertThat(actual.deposit().getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.event()).extracting("reference").isEqualTo(PREFIX + ":DROPPED:1");
    }

    static Stream<ExtraDeposit> refundsStoppedForAnOperator() {
      var asked = refundScreening(cryptoAmount("0.3", Asset.BTC));
      return Stream.of(refundScreened(asked, ScreeningDecision.HOLD, RefundFeeQuote.NOT_READ),
        refundScreened(asked, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ),
        asked.timedOut(REFUND_SCREENING_1).deposit(),
        refundScreened(asked, ScreeningDecision.PROCEED, RefundFeeQuote.REFUSED),
        refundScreened(asked, ScreeningDecision.PROCEED, RefundFeeQuote.of(cryptoAmount("0.3", Asset.BTC))));
    }

    @ParameterizedTest
    @MethodSource("refundsStoppedForAnOperator")
    void shouldStopTheRefundForAnOperator(ExtraDeposit deposit) {
      // when
      var actual = deposit.refundStopped();

      // then
      assertThat(actual).isTrue();
    }

    static Stream<ExtraDeposit> refundsNotStopped() {
      return Stream.of(refundScreening(cryptoAmount("0.3", Asset.BTC)),
        withStatus(ExtraDepositTest.posted(), ExtraDeposit.Status.REFUND_UNAVAILABLE));
    }

    @ParameterizedTest
    @MethodSource("refundsNotStopped")
    void shouldNotStopTheRefundWhileTheScreeningIsAwaitedOrForAnIrregularDeposit(ExtraDeposit deposit) {
      // when
      var actual = deposit.refundStopped();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRestartTheCooldownOnlyOnceSettledAndNotDropped() {
      // given
      var dropped = last(confirming().toBuilder().kind(ExtraDeposit.Kind.COOLDOWN).build(),
        confirming().toBuilder().kind(ExtraDeposit.Kind.COOLDOWN).build().droppedSteps(SOME_DEPOSIT_CLOCK));

      // when / then
      assertThat(screened(cryptoAmount("0.3", Asset.BTC)).restartsTheCooldown()).isFalse();
      assertThat(dropped.restartsTheCooldown()).isFalse();
      assertThat(withStatus(posted(cryptoAmount("0.3", Asset.BTC)), ExtraDeposit.Status.CLOSED)
        .restartsTheCooldown()).isTrue();
      assertThat(withStatus(ExtraDepositTest.posted(), ExtraDeposit.Status.CLOSED).restartsTheCooldown()).isFalse();
      assertThat(withStatus(posted(cryptoAmount("0.0001", Asset.BTC)), ExtraDeposit.Status.CLOSED)
        .restartsTheCooldown()).isFalse();
    }
  }

  @Nested
  class WhenDroppedAfterItsReturn {

    private ExtraDeposit returned() {
      var triggered = returnTriggered();
      return last(triggered, triggered.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.COMPLETED, RETURN_HASH, null), SOME_DEPOSIT_CLOCK));
    }

    private ExtraDeposit dropped(ExtraDeposit deposit) {
      return last(deposit, deposit.droppedSteps(SOME_DEPOSIT_CLOCK));
    }

    @Test
    void shouldOweAWriteOffOfTheDepositCreditingCustodyOnceTheReturnWentOut() {
      // given
      var dropped = dropped(returned());
      var expected = extraDepositDropLoss(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, eth("1.25"));

      // when
      var actual = dropped.dropLoss();

      // then
      assertThat(actual).contains(expected);
    }

    @Test
    void shouldOweTheSameWriteOffWhenTheReturnCompletesAfterTheDrop() {
      // given
      var droppedInFlight = dropped(returnTriggered());
      var completed = last(droppedInFlight, droppedInFlight.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.COMPLETED, RETURN_HASH, null), SOME_DEPOSIT_CLOCK));

      // when
      var actual = completed.dropLoss();

      // then
      assertThat(actual).contains(extraDepositDropLoss(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, eth("1.25")));
    }

    @Test
    void shouldOweNothingForAReturnStillInFlight() {
      // given
      var droppedInFlight = dropped(returnTriggered());

      // when
      var actual = droppedInFlight.dropLoss();

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldOweNothingForAFailedReturn() {
      // given
      var droppedInFlight = dropped(returnTriggered());
      var failed = last(droppedInFlight, droppedInFlight.transferSteps(PREFIX + ":RETURN:1",
        new TransferResult(TransferOutcome.FAILED, null, null), SOME_DEPOSIT_CLOCK));

      // when
      var actual = failed.dropLoss();

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldOweNothingForAReturnWithNoDrop() {
      // when
      var actual = returned().dropLoss();

      // then
      assertThat(actual).isEmpty();
    }
  }
}
