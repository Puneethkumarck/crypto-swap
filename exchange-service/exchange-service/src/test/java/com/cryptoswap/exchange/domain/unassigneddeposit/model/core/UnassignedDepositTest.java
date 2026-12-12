package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FAILURE_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_PAID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.OTHER_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.OTHER_RETURN_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.bothPostingsRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedWhilePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.feePostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.PostingRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositStateUpdater;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UnassignedDepositTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);

  private static CryptoAmount btc(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.BTC);
  }

  @Nested
  class WhenCreated {

    @Test
    void shouldBeConfirmingWithTheDepositAndTheConfirmationsItsAssetNeeds() {
      // when
      var actual = UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(1), 2, SOME_DEPOSIT_CLOCK);

      // then
      var deposit = actual.unassignedDeposit();
      assertThat(actual.event()).isNull();
      assertThat(deposit).isEqualTo(
        UnassignedDeposit.builder()
          .id(deposit.id())
          .publicId(deposit.publicId())
          .transferId(SOME_TRANSFER_ID)
          .depositAddress(UNASSIGNED_ADDRESS)
          .transactionHash(SOME_TRANSACTION_HASH)
          .amount(DEPOSIT_AMOUNT)
          .confirmations(1)
          .requiredConfirmations(2)
          .firstSeenAt(SOME_DEPOSIT_TIME)
          .returnOrders(List.of())
          .postingRetries(List.of())
          .statusHistory(List.of(new StatusHistory(UnassignedDeposit.Status.CONFIRMING,
            SOME_DEPOSIT_TIME.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null)))
          .build());
    }

    @Test
    void shouldDeriveItsKeyFromTheTransferAndTheAddress() {
      // when
      var actual = confirmingDeposit().key();

      // then
      assertThat(actual).isEqualTo("449332a971451e89a32d1c725d3a50004e467092").hasSize(UnassignedDeposit.KEY_LENGTH);
    }

    @Test
    void shouldGiveTwoAddressesCreditedByOneTransferTwoKeys() {
      // when
      var first = UnassignedDeposit.keyOf("ab", "c");
      var second = UnassignedDeposit.keyOf("a", "bc");

      // then
      assertThat(first).isNotEqualTo(second);
    }

    @Test
    void shouldReadTheKeyAReferenceStartsWith() {
      // when
      var actual = List.of(UnassignedDeposit.keyOfReference(KEY + ":RETURN_TRIGGERED:2"),
        UnassignedDeposit.keyOfReference(KEY));

      // then
      assertThat(actual).containsExactly(KEY, KEY);
    }

    @Test
    void shouldRefuseABlankDepositAddress() {
      // when / then
      assertThatThrownBy(() -> confirmingDeposit().toBuilder().depositAddress(" ").build())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("An unassigned deposit has a Deposit Address");
    }

    @Test
    void shouldRefuseAnEmptyHistory() {
      // when / then
      assertThatThrownBy(() -> confirmingDeposit().toBuilder().statusHistory(List.of()).build())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("An unassigned deposit has at least one status");
    }
  }

  @Nested
  class WhenReported {

    @Test
    void shouldRaiseTheConfirmationsBelowTheCount() {
      // given
      var deposit = UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(0), 2, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();

      // when
      var steps = deposit.depositSteps(unassignedSeenDeposit(1), SOME_DEPOSIT_CLOCK);
      var actual = steps.getFirst().apply(deposit);

      // then
      assertThat(steps).hasSize(1);
      assertThat(actual.event()).isNull();
      assertThat(actual.unassignedDeposit()).isEqualTo(deposit.toBuilder().confirmations(1).build());
    }

    @Test
    void shouldConfirmAndRequestThePostingOnceTheCountIsReached() {
      // given
      var deposit = confirmingDeposit();

      // when
      var actual = depositPostingTriggered(deposit);

      // then
      assertThat(actual.confirmations()).isEqualTo(2);
      assertThat(actual.statusHistory()).extracting(StatusHistory::status).containsExactly(
        UnassignedDeposit.Status.CONFIRMING, UnassignedDeposit.Status.CONFIRMED,
        UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
      assertThat(actual.awaitedReference()).contains(KEY + ":DEPOSIT_POSTING_TRIGGERED");
    }

    @Test
    void shouldRequestThePostingOfTheAmountAtCustodyOwedToItsSender() {
      // given
      var confirmed = confirmingDeposit().confirmed(SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = confirmed.depositPostingTriggered(SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(confirmed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":DEPOSIT_POSTING_TRIGGERED", UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, DEPOSIT_AMOUNT),
          new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
    }

    @Test
    void shouldChangeNothingOnceConfirmed() {
      // when
      var actual = depositPostingTriggered().depositSteps(unassignedSeenDeposit(5), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldChangeNothingForAReportWithNoMoreConfirmations() {
      // when
      var actual = confirmingDeposit().depositSteps(unassignedSeenDeposit(1), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefuseConfirmationsThatDoNotRise() {
      // when / then
      assertThatThrownBy(() -> confirmingDeposit().confirmationsRose(1))
        .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldDropWhileConfirming() {
      // when
      var actual = droppedDeposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DROPPED);
      assertThat(actual.statusHistory().getLast().reason())
        .isEqualTo("The custody vendor reports the transfer dropped");
      assertThat(actual.depositSteps(unassignedSeenDeposit(2), SOME_DEPOSIT_CLOCK)).isEmpty();
    }
  }

  @Nested
  class WhenPosted {

    @Test
    void shouldCompleteForAPostedResult() {
      // when
      var actual = depositPostingTriggered().depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual.event()).isNull();
      assertThat(actual.unassignedDeposit().getCurrentState())
        .isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED);
      assertThat(actual.unassignedDeposit().isReturnable()).isTrue();
      assertThat(actual.unassignedDeposit().awaitedReference()).isEmpty();
    }

    @Test
    void shouldFailForARefusedResult() {
      // when
      var actual = depositPostingTriggered().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED);
      assertThat(actual.statusHistory().getLast().reason()).isEqualTo("ledger-service refused the Posting");
      assertThat(actual.isReturnable()).isFalse();
    }
  }

  @Nested
  class WhenDroppedAfterItsConfirmations {

    private static final String DROPPED_REASON = "The custody vendor reports the transfer dropped";
    private static final UnassignedDepositPostingRequested MIRROR = new UnassignedDepositPostingRequested(
      depositPostingCompleted().publicId(), UNASSIGNED_ADDRESS, KEY + ":DEPOSIT_DROPPED",
      UnassignedDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT)));

    @Test
    void shouldReverseAPostedDepositWithAMirrorPosting() {
      // given
      var posted = depositPostingCompleted();
      var dropped = posted.toBuilder().droppedAt(SOME_DROP_TIME).build();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(posted, posted.dropSteps(SOME_DROP_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(dropped, null),
        new UnassignedDepositChangeResult(withStatus(dropped, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED,
          DROPPED_REASON, SOME_DROP_CLOCK), mirrorOf(posted)));
    }

    @Test
    void shouldOnlyRecordTheDropWhileItsPostingIsInFlight() {
      // given
      var triggered = depositPostingTriggered();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DROP_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(triggered.toBuilder()
        .droppedAt(SOME_DROP_TIME).build(), null));
    }

    static Stream<UnassignedDeposit> depositsADropDoesNotReverse() {
      return Stream.of(depositPostingTriggered().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit(), returnTriggered(), returnCompleted(), returnPostingTriggered(),
        returnFeePostingTriggered(), returnFeePostingFailed());
    }

    static Stream<UnassignedDeposit> postedDepositsWithNoReturnGoneOut() {
      return Stream.of(returnFailed(),
        returnFeePostingTriggered().returnFeePosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
    }

    @ParameterizedTest
    @MethodSource("postedDepositsWithNoReturnGoneOut")
    void shouldReverseADepositWhoseReturnFailed(UnassignedDeposit deposit) {
      // given
      var dropped = deposit.toBuilder().droppedAt(SOME_DROP_TIME).build();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(deposit, deposit.dropSteps(SOME_DROP_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(dropped, null),
        new UnassignedDepositChangeResult(withStatus(dropped, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED,
          DROPPED_REASON, SOME_DROP_CLOCK), mirrorOf(deposit)));
    }

    @Test
    void shouldReverseADepositDroppedWhileItsFeePostingWasRefusedOnceTheRetriedFeeIsPosted() {
      // given
      var failed = returnFeePostingFailed();
      var dropped = new UnassignedDepositStateUpdater().apply(failed, failed.dropSteps(SOME_DROP_CLOCK)).getLast()
        .unassignedDeposit();
      var retried = dropped.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
      var feePosted = withStatus(retried, UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED, null,
        SOME_DEPOSIT_CLOCK);

      // when
      var actual = new UnassignedDepositStateUpdater().apply(retried,
        retried.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(feePosted, null),
        new UnassignedDepositChangeResult(withStatus(feePosted, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED,
          DROPPED_REASON, SOME_DEPOSIT_CLOCK), mirrorOf(failed)));
    }

    @Test
    void shouldReverseADepositDroppedWhileItsReturnWasInFlightOnceTheReturnFailsWithNoFee() {
      // given
      var triggered = returnTriggered();
      var dropped = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DROP_CLOCK))
        .getLast().unassignedDeposit();
      var failed = dropped.returnFailed(null, FAILURE_REASON, null, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(dropped, dropped.returnFailedSteps(null, FAILURE_REASON,
        null, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(failed, null),
        new UnassignedDepositChangeResult(withStatus(failed, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED,
          DROPPED_REASON, SOME_DEPOSIT_CLOCK), mirrorOf(triggered)));
    }

    @Test
    void shouldPostTheFeeFirstForADepositDroppedWhileItsReturnWasInFlight() {
      // given
      var triggered = returnTriggered();
      var dropped = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DROP_CLOCK))
        .getLast().unassignedDeposit();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(dropped, dropped.returnFailedSteps(RETURN_HASH,
        FAILURE_REASON, FEE_PAID, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).extracting(result -> result.unassignedDeposit().getCurrentState())
        .containsExactly(UnassignedDeposit.Status.RETURN_FAILED, UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED);
    }

    @ParameterizedTest
    @MethodSource("depositsADropDoesNotReverse")
    void shouldOnlyRecordTheDropOfARefusedPostingOrAReturnedDeposit(UnassignedDeposit deposit) {
      // when
      var actual = new UnassignedDepositStateUpdater().apply(deposit, deposit.dropSteps(SOME_DROP_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(deposit.toBuilder()
        .droppedAt(SOME_DROP_TIME).build(), null));
    }

    static Stream<UnassignedDeposit> depositsWhoseDropIsRecorded() {
      return Stream.of(droppedDeposit(), dropPostingTriggered(), droppedWhilePostingTriggered());
    }

    @ParameterizedTest
    @MethodSource("depositsWhoseDropIsRecorded")
    void shouldChangeNothingForADropAlreadyRecorded(UnassignedDeposit deposit) {
      // when
      var actual = deposit.dropSteps(SOME_DROP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldReverseOnceTheInFlightPostingIsPosted() {
      // given
      var dropped = droppedWhilePostingTriggered();
      var posted = withStatus(dropped, UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED, null,
        SOME_DEPOSIT_CLOCK);

      // when
      var actual = new UnassignedDepositStateUpdater().apply(dropped,
        dropped.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(posted, null),
        new UnassignedDepositChangeResult(withStatus(posted, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED,
          DROPPED_REASON, SOME_DEPOSIT_CLOCK), mirrorOf(dropped)));
    }

    @Test
    void shouldNotReverseARefusedInFlightPosting() {
      // given
      var dropped = droppedWhilePostingTriggered();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(dropped,
        dropped.postedSteps(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(withStatus(dropped,
        UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED, "ledger-service refused the Posting", SOME_DEPOSIT_CLOCK),
        null));
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldEndTheMirrorPosting(PostingOutcome outcome) {
      // given
      var reversing = dropPostingTriggered();
      var expected = outcome == PostingOutcome.POSTED
        ? withStatus(reversing, UnassignedDeposit.Status.DROP_POSTING_COMPLETED, null, SOME_DEPOSIT_CLOCK)
        : withStatus(reversing, UnassignedDeposit.Status.DROP_POSTING_FAILED, "ledger-service refused the Posting",
          SOME_DEPOSIT_CLOCK);

      // when
      var actual = reversing.postedSteps(outcome, SOME_DEPOSIT_CLOCK).getFirst().apply(reversing);

      // then
      assertThat(actual).isEqualTo(new UnassignedDepositChangeResult(expected, null));
    }

    @Test
    void shouldAwaitTheMirrorPostingWhileReversing() {
      // given
      var reversing = dropPostingTriggered();

      // when
      var actual = reversing.awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":DEPOSIT_DROPPED");
    }

    private static UnassignedDepositPostingRequested mirrorOf(UnassignedDeposit deposit) {
      return new UnassignedDepositPostingRequested(deposit.publicId(), MIRROR.depositAddress(), MIRROR.reference(),
        MIRROR.description(), MIRROR.entries());
    }
  }

  @Nested
  class WhenReturnRequested {

    @Test
    void shouldSendTheDepositLessTheFeeEstimateUnderItsFirstReference() {
      // given
      var deposit = depositPostingCompleted();

      // when
      var actual = deposit.returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK);

      // then
      var returned = actual.unassignedDeposit();
      assertThat(returned.depositReturn()).isEqualTo(new DepositReturn(1, SOME_RETURN_KEY, RETURN_ADDRESS,
        SOME_REASON, ALICE_USER.name(), btc("0.00995"), FEE_ESTIMATE, null, null, null));
      assertThat(returned.statusHistory().getLast()).isEqualTo(StatusHistory.newStatus(
        UnassignedDeposit.Status.RETURN_TRIGGERED, ALICE_USER, SOME_REASON, SOME_ACTION_CLOCK));
      assertThat(actual.event()).isEqualTo(new UnassignedDepositReturnRequested(deposit.publicId(),
        UNASSIGNED_ADDRESS, SOME_TRANSFER_ID, KEY + ":RETURN_TRIGGERED:1", RETURN_ADDRESS, btc("0.00995")));
      assertThat(returned.returnReference()).hasSizeLessThanOrEqualTo(64);
    }

    @Test
    void shouldSendATokenWholeWithholdingNothing() {
      // given
      var usdt = new CryptoAmount(new BigDecimal("25"), Asset.USDT);
      var deposit = depositPostingCompleted(usdt);

      // when
      var actual = deposit.returnRequested(SOME_RETURN_ORDER, null, SOME_ACTION_CLOCK).unassignedDeposit();

      // then
      assertThat(actual.depositReturn()).extracting(DepositReturn::amount, DepositReturn::withheld)
        .containsExactly(usdt, new CryptoAmount(BigDecimal.ZERO, Asset.USDT));
    }

    @Test
    void shouldRefuseADepositNoLargerThanTheFee() {
      // given
      var deposit = depositPostingCompleted(btc("0.00005"));

      // when / then
      assertThatThrownBy(() -> deposit.returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK))
        .isInstanceOf(DepositBelowNetworkFeeException.class)
        .hasMessage("Unassigned deposit %s of 0.00005 BTC is no larger than the network fee of 0.00005 BTC"
          .formatted(deposit.publicId()));
    }

    @Test
    void shouldRefuseABtcReturnWithNoFeeEstimate() {
      // when / then
      assertThatThrownBy(() -> depositPostingCompleted().returnRequested(SOME_RETURN_ORDER, null, SOME_ACTION_CLOCK))
        .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRefuseAFeeInAnotherAsset() {
      // given
      var fee = new CryptoAmount(new BigDecimal("0.001"), Asset.ETH);

      // when / then
      assertThatThrownBy(() -> depositPostingCompleted().returnRequested(SOME_RETURN_ORDER, fee, SOME_ACTION_CLOCK))
        .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRefuseADepositThatCannotBeReturnedNow() {
      // given
      var deposits = List.of(confirmingDeposit(), droppedDeposit(), depositPostingTriggered(), returnTriggered(),
        returnCompleted(), returnPostingTriggered(), dropPostingTriggered(),
        dropPostingTriggered().dropPosted(PostingOutcome.POSTED, SOME_DROP_CLOCK).unassignedDeposit(),
        dropPostingTriggered().dropPosted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).unassignedDeposit(),
        returnFeePostingTriggered(), returnFeePostingFailed());

      // when
      var refused = deposits.stream().filter(deposit -> {
        try {
          deposit.returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK);
          return false;
        } catch (DepositNotReturnableException e) {
          return true;
        }
      }).toList();

      // then
      assertThat(refused).isEqualTo(deposits);
    }

    @Test
    void shouldSendAgainAfterAFailureUnderTheNextReference() {
      // given
      var order = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, "Second try", BOB_USER);

      // when
      var actual = returnFailed().returnRequested(order, FEE_ESTIMATE, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.unassignedDeposit().depositReturn()).extracting(DepositReturn::attempt,
        DepositReturn::idempotencyKey, DepositReturn::failureReason).containsExactly(2, OTHER_RETURN_KEY, null);
      assertThat(actual.event()).extracting("reference").isEqualTo(KEY + ":RETURN_TRIGGERED:2");
    }

    @Test
    void shouldKnowAReplayOfItsLatestReturn() {
      // when
      var actual = List.of(returnTriggered().isReplayOf(SOME_RETURN_ORDER),
        returnTriggered().isReplayOf(new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, SOME_REASON, ALICE_USER)),
        depositPostingCompleted().isReplayOf(SOME_RETURN_ORDER));

      // then
      assertThat(actual).containsExactly(true, false, false);
    }

    @Test
    void shouldRefuseItsKeyWithAnotherPayload() {
      // given
      var order = new ReturnOrder(SOME_RETURN_KEY, "bc1qanother0address", SOME_REASON, ALICE_USER);

      // when / then
      assertThatThrownBy(() -> returnTriggered().isReplayOf(order))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different return".formatted(SOME_RETURN_KEY));
    }
    @Test
    void shouldKnowAReplayOfAnEarlierAttempt() {
      // given
      var secondOrder = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, SOME_REASON, ALICE_USER);
      var retried = returnFailed().returnRequested(secondOrder, FEE_ESTIMATE, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnFailed(null, FAILURE_REASON, null, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = retried.isReplayOf(SOME_RETURN_ORDER);

      // then
      assertThat(actual).isTrue();
      assertThat(retried.returnOrders()).containsExactly(SOME_RETURN_ORDER, secondOrder);
    }

    @Test
    void shouldRefuseAnEarlierAttemptsKeyWithAnotherPayload() {
      // given
      var retried = returnFailed().returnRequested(new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, SOME_REASON,
        ALICE_USER), FEE_ESTIMATE, SOME_ACTION_CLOCK).unassignedDeposit();
      var order = new ReturnOrder(SOME_RETURN_KEY, "bc1qanother0address", SOME_REASON, ALICE_USER);

      // when / then
      assertThatThrownBy(() -> retried.isReplayOf(order))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different return".formatted(SOME_RETURN_KEY));
    }
  }

  @Nested
  class WhenReturnSettled {

    @Test
    void shouldKeepTheHashAndFeeOfACompletedReturn() {
      // when
      var actual = returnCompleted();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.RETURN_COMPLETED);
      assertThat(actual.depositReturn()).extracting(DepositReturn::transactionHash, DepositReturn::networkFee)
        .containsExactly(RETURN_HASH, FEE_PAID);
    }

    @Test
    void shouldKeepTheReasonOfAFailedReturnAndBeReturnableAgain() {
      // when
      var actual = returnFailed();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.RETURN_FAILED);
      assertThat(actual.depositReturn()).extracting(DepositReturn::failureReason).isEqualTo(FAILURE_REASON);
      assertThat(actual.statusHistory().getLast().reason()).isEqualTo(FAILURE_REASON);
      assertThat(actual.isReturnable()).isTrue();
    }

    @Test
    void shouldRequestTheFeePostingOfAReturnThatFailedAfterItWasSent() {
      // given
      var triggered = returnTriggered();
      var failed = triggered.returnFailed(RETURN_HASH, FAILURE_REASON, FEE_PAID, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(triggered, triggered.returnFailedSteps(RETURN_HASH,
        FAILURE_REASON, FEE_PAID, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(new UnassignedDepositChangeResult(failed, null),
        new UnassignedDepositChangeResult(withStatus(failed, UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED,
          null, SOME_DEPOSIT_CLOCK),
          new UnassignedDepositPostingRequested(triggered.publicId(), UNASSIGNED_ADDRESS,
            KEY + ":RETURN_FEE_POSTING_TRIGGERED:1", UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
              new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, FEE_PAID),
              new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, FEE_PAID)))));
    }

    @Test
    void shouldRequestTheEthFeePostingOfAFailedTokenReturn() {
      // given
      var usdt = new CryptoAmount(new BigDecimal("100"), Asset.USDT);
      var ethFee = new CryptoAmount(new BigDecimal("0.002"), Asset.ETH);
      var triggered = depositPostingCompleted(usdt).returnRequested(SOME_RETURN_ORDER, null, SOME_ACTION_CLOCK)
        .unassignedDeposit();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(triggered, triggered.returnFailedSteps(RETURN_HASH,
        FAILURE_REASON, ethFee, SOME_DEPOSIT_CLOCK)).getLast().event();

      // then
      assertThat(actual).isEqualTo(new UnassignedDepositPostingRequested(triggered.publicId(), UNASSIGNED_ADDRESS,
        KEY + ":RETURN_FEE_POSTING_TRIGGERED:1", UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, ethFee),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, ethFee))));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "0")
    void shouldOnlyFailAReturnThatPaidNoFee(@Nullable String fee) {
      // given
      var triggered = returnTriggered();
      var paid = fee == null ? null : btc(fee);

      // when
      var actual = new UnassignedDepositStateUpdater().apply(triggered, triggered.returnFailedSteps(null,
        FAILURE_REASON, paid, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).containsExactly(triggered.returnFailed(null, FAILURE_REASON, paid, SOME_DEPOSIT_CLOCK));
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldEndTheFeePosting(PostingOutcome outcome) {
      // given
      var triggered = returnFeePostingTriggered();
      var expected = outcome == PostingOutcome.POSTED
        ? withStatus(triggered, UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED, null, SOME_DEPOSIT_CLOCK)
        : withStatus(triggered, UnassignedDeposit.Status.RETURN_FEE_POSTING_FAILED,
          "ledger-service refused the Posting", SOME_DEPOSIT_CLOCK);

      // when
      var actual = triggered.postedSteps(outcome, SOME_DEPOSIT_CLOCK).getFirst().apply(triggered)
        .unassignedDeposit();

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldSendAgainAfterTheFeePostingUnderTheNextReference() {
      // given
      var feePosted = returnFeePostingTriggered().returnFeePosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();
      var order = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, "Second try", BOB_USER);

      // when
      var actual = feePosted.returnRequested(order, FEE_ESTIMATE, SOME_ACTION_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new UnassignedDepositReturnRequested(feePosted.publicId(), UNASSIGNED_ADDRESS,
        SOME_TRANSFER_ID, KEY + ":RETURN_TRIGGERED:2", RETURN_ADDRESS, btc("0.00995")));
    }

    @Test
    void shouldCutAFailureReasonLongerThanItsColumn() {
      // when
      var actual = returnTriggered().returnFailed(null, "x".repeat(2000), null, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();

      // then
      assertThat(actual.statusHistory().getLast().reason()).hasSize(StatusHistory.MAX_REASON_LENGTH);
    }

    @Test
    void shouldRequestTheReturnPostingWithTheWithheldAndPaidFee() {
      // given
      var completed = returnCompleted();

      // when
      var actual = completed.returnPostingTriggered(SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(completed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":RETURN_POSTING_TRIGGERED:1", UnassignedDeposit.DEPOSIT_RETURNED, List.of(
          new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, btc("0.00995")),
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, FEE_ESTIMATE),
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, FEE_PAID),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, FEE_PAID))));
      assertThat(actual.unassignedDeposit().awaitedReference()).contains(KEY + ":RETURN_POSTING_TRIGGERED:1");
    }

    @Test
    void shouldRecordATokenReturnWithItsEthFeeAndNothingWithheld() {
      // given
      var usdt = new CryptoAmount(new BigDecimal("25"), Asset.USDT);
      var ethFee = new CryptoAmount(new BigDecimal("0.0004"), Asset.ETH);
      var completed = depositPostingCompleted(usdt).returnRequested(SOME_RETURN_ORDER, null, SOME_ACTION_CLOCK)
        .unassignedDeposit().returnCompleted(RETURN_HASH, ethFee, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = completed.returnPostingTriggered(SOME_DEPOSIT_CLOCK).event();

      // then
      assertThat(actual).extracting("entries").isEqualTo(List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, usdt),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, usdt),
        new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, ethFee),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, ethFee)));
    }

    @Test
    void shouldRecordNoFeeWhenNoneWasReported() {
      // given
      var completed = returnTriggered().returnCompleted(RETURN_HASH, null, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = completed.returnPostingTriggered(SOME_DEPOSIT_CLOCK).event();

      // then
      assertThat(actual).extracting("entries").isEqualTo(List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, btc("0.00995")),
        new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, FEE_ESTIMATE)));
    }

    @Test
    void shouldCompleteOrFailTheReturnPosting() {
      // when
      var actual = List.of(
        returnPostingTriggered().returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit()
          .getCurrentState(),
        returnPostingTriggered().returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit()
          .getCurrentState());

      // then
      assertThat(actual).containsExactly(UnassignedDeposit.Status.RETURN_POSTING_COMPLETED,
        UnassignedDeposit.Status.RETURN_POSTING_FAILED);
    }

    @Test
    void shouldWaitOnNoReferenceOnceSettled() {
      // when
      var actual = List.of(confirmingDeposit().awaitedReference(), returnFailed().awaitedReference(),
        returnPostingTriggered().returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit()
          .awaitedReference());

      // then
      assertThat(actual).containsOnly(Optional.empty());
    }
  }

  @Nested
  class WhenPostingRetried {

    @Test
    void shouldRetryARefusedDepositPostingUnderItsSecondReference() {
      // given
      var failed = depositPostingFailed();

      // when
      var actual = failed.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      var retried = actual.unassignedDeposit();
      assertThat(retried.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
      assertThat(retried.statusHistory().getLast()).extracting(StatusHistory::changedBy, StatusHistory::reason)
        .containsExactly(ALICE_USER, RETRY_REASON);
      assertThat(retried.postingRetries()).containsExactly(new PostingRetry(SOME_RETRY_KEY, RetriedPosting.DEPOSIT,
        null, RETRY_REASON, ALICE_USER));
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(failed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":DEPOSIT_POSTING_TRIGGERED:2", UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, DEPOSIT_AMOUNT),
          new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
    }

    @Test
    void shouldRetryARefusedReturnPostingUnderItsAttemptsSecondReference() {
      // given
      var failed = returnPostingFailed();
      var first = (UnassignedDepositPostingRequested) Objects.requireNonNull(
        returnCompleted().returnPostingTriggered(SOME_DEPOSIT_CLOCK).event());

      // when
      var actual = failed.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.unassignedDeposit().getCurrentState())
        .isEqualTo(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED);
      assertThat(actual.unassignedDeposit().postingRetries()).containsExactly(new PostingRetry(SOME_RETRY_KEY,
        RetriedPosting.RETURN, 1, RETRY_REASON, ALICE_USER));
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(failed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":RETURN_POSTING_TRIGGERED:1:2", UnassignedDeposit.DEPOSIT_RETURNED,
        first.entries()));
    }

    @ParameterizedTest
    @EnumSource(value = UnassignedDeposit.Status.class, mode = EnumSource.Mode.EXCLUDE, names = {
      "DEPOSIT_POSTING_FAILED", "RETURN_POSTING_FAILED", "DROP_POSTING_FAILED", "RETURN_FEE_POSTING_FAILED"})
    void shouldOfferNoRetryInAnyOtherStatus(UnassignedDeposit.Status status) {
      // given
      var deposit = withStatus(returnTriggered(), status, null, SOME_DEPOSIT_CLOCK);

      // when / then
      assertThatThrownBy(() -> deposit.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK))
        .isInstanceOf(PostingRetryNotOfferedException.class);
    }

    @Test
    void shouldNameTheDepositAndItsStatusWhenNotOffered() {
      // given
      var deposit = depositPostingCompleted();

      // when / then
      assertThatThrownBy(() -> deposit.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK))
        .isInstanceOf(PostingRetryNotOfferedException.class)
        .hasMessage("Unassigned deposit %s offers no Posting retry in status DEPOSIT_POSTING_COMPLETED"
          .formatted(deposit.publicId()));
    }

    @Test
    void shouldRetryARefusedDropPostingUnderItsSecondReference() {
      // given
      var failed = dropPostingFailed();

      // when
      var actual = failed.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      var retried = actual.unassignedDeposit();
      assertThat(retried.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(retried.statusHistory().getLast()).extracting(StatusHistory::changedBy, StatusHistory::reason)
        .containsExactly(ALICE_USER, RETRY_REASON);
      assertThat(retried.postingRetries()).containsExactly(new PostingRetry(SOME_RETRY_KEY, RetriedPosting.DROP,
        null, RETRY_REASON, ALICE_USER));
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(failed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":DEPOSIT_DROPPED:2", UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
    }

    @Test
    void shouldNumberADropRetryRefusedAgainNext() {
      // given
      var refusedAgain = dropPostingRetried().dropPosted(PostingOutcome.REFUSED, SOME_DROP_CLOCK)
        .unassignedDeposit();

      // when
      var actual = refusedAgain.postingRetried(OTHER_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(dropPostingRequestedUnder(refusedAgain, KEY + ":DEPOSIT_DROPPED:3"));
    }

    @Test
    void shouldNumberTheDropPostingsRetriesApartFromTheDeposits() {
      // given
      var posted = depositPostingRetried().depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();
      var dropFailed = dropPostingTriggered(posted).dropPosted(PostingOutcome.REFUSED, SOME_DROP_CLOCK)
        .unassignedDeposit();

      // when
      var actual = dropFailed.postingRetried(OTHER_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(dropPostingRequestedUnder(dropFailed, KEY + ":DEPOSIT_DROPPED:2"));
    }

    private static UnassignedDepositPostingRequested dropPostingRequestedUnder(UnassignedDeposit deposit,
      String reference) {
      return new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS, reference,
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT)));
    }

    @Test
    void shouldRetryARefusedFeePostingUnderItsAttemptsSecondReference() {
      // given
      var failed = returnFeePostingFailed();

      // when
      var actual = failed.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.unassignedDeposit().getCurrentState())
        .isEqualTo(UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED);
      assertThat(actual.unassignedDeposit().postingRetries()).containsExactly(new PostingRetry(SOME_RETRY_KEY,
        RetriedPosting.FEE, 1, RETRY_REASON, ALICE_USER));
      assertThat(actual.event()).isEqualTo(new UnassignedDepositPostingRequested(failed.publicId(),
        UNASSIGNED_ADDRESS, KEY + ":RETURN_FEE_POSTING_TRIGGERED:1:2", UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, FEE_PAID),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, FEE_PAID))));
    }

    @Test
    void shouldAwaitTheRetriedFeePostingsReference() {
      // when
      var actual = feePostingRetried().awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":RETURN_FEE_POSTING_TRIGGERED:1:2");
    }

    @Test
    void shouldReturnAgainOnceTheRetriedFeeIsPosted() {
      // given
      var posted = feePostingRetried().postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).getFirst()
        .apply(feePostingRetried()).unassignedDeposit();
      var order = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, "Second try", BOB_USER);

      // when
      var actual = posted.returnRequested(order, FEE_ESTIMATE, SOME_ACTION_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new UnassignedDepositReturnRequested(posted.publicId(), UNASSIGNED_ADDRESS,
        SOME_TRANSFER_ID, KEY + ":RETURN_TRIGGERED:2", RETURN_ADDRESS, btc("0.00995")));
    }

    @Test
    void shouldAwaitTheRetriedDropPostingsReference() {
      // when
      var actual = dropPostingRetried().awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":DEPOSIT_DROPPED:2");
    }

    @Test
    void shouldCompleteARetriedDropPosting() {
      // when
      var actual = dropPostingRetried().dropPosted(PostingOutcome.POSTED, SOME_DROP_CLOCK).unassignedDeposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DROP_POSTING_COMPLETED);
    }

    @Test
    void shouldNumberARetryRefusedAgainNext() {
      // given
      var refusedAgain = depositPostingRetried().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();

      // when
      var actual = refusedAgain.postingRetried(OTHER_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.event()).extracting("reference").isEqualTo(KEY + ":DEPOSIT_POSTING_TRIGGERED:3");
    }

    @Test
    void shouldNumberTheReturnPostingsRetriesApartFromTheDeposits() {
      // when
      var actual = bothPostingsRetried().awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":RETURN_POSTING_TRIGGERED:1:2");
    }

    @Test
    void shouldNumberTheRetriesOfALaterReturnAttemptAfresh() {
      // given
      var secondOrder = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS, SOME_REASON, ALICE_USER);
      var secondRefused = returnFailed().returnRequested(secondOrder, FEE_ESTIMATE, SOME_ACTION_CLOCK)
        .unassignedDeposit().returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = secondRefused.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);

      // then
      assertThat(actual.event()).extracting("reference").isEqualTo(KEY + ":RETURN_POSTING_TRIGGERED:2:2");
    }

    @Test
    void shouldAwaitTheRetriedDepositPostingsReference() {
      // when
      var actual = depositPostingRetried().awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":DEPOSIT_POSTING_TRIGGERED:2");
    }

    @Test
    void shouldAwaitTheRetriedReturnPostingsReference() {
      // when
      var actual = returnPostingRetried().awaitedReference();

      // then
      assertThat(actual).contains(KEY + ":RETURN_POSTING_TRIGGERED:1:2");
    }

    @Test
    void shouldCompleteARetriedDepositPostingAndBeReturnable() {
      // given
      var retried = depositPostingRetried();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(retried,
        retried.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED);
      assertThat(actual.isReturnable()).isTrue();
    }

    @Test
    void shouldReverseADroppedDepositOnceItsRetriedPostingIsPosted() {
      // given
      var failed = depositPostingFailed();
      var dropped = new UnassignedDepositStateUpdater().apply(failed, failed.dropSteps(SOME_DROP_CLOCK)).getLast()
        .unassignedDeposit();
      var retried = dropped.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();

      // when
      var actual = new UnassignedDepositStateUpdater().apply(retried,
        retried.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(result -> result.unassignedDeposit().getCurrentState()).toList())
        .containsExactly(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED,
          UnassignedDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.getLast().event()).extracting("reference").isEqualTo(KEY + ":DEPOSIT_DROPPED");
    }

    @ParameterizedTest
    @MethodSource("retryOrders")
    void shouldKnowAReplayOfEveryEarlierRetryAfterTheDepositMovedOn(PostingRetryOrder order) {
      // given
      var retriedTwice = depositPostingRetried().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit().postingRetried(OTHER_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit()
        .depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit();

      // when
      var actual = retriedTwice.isReplayOf(order);

      // then
      assertThat(actual).isTrue();
    }

    static Stream<PostingRetryOrder> retryOrders() {
      return Stream.of(SOME_POSTING_RETRY_ORDER, OTHER_POSTING_RETRY_ORDER);
    }

    @Test
    void shouldNotTakeANewKeyForAReplay() {
      // when
      var actual = depositPostingRetried().isReplayOf(OTHER_POSTING_RETRY_ORDER);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotTakeTheFirstRetryForAReplay() {
      // when
      var actual = depositPostingFailed().isReplayOf(SOME_POSTING_RETRY_ORDER);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseARetrysKeyWithAnotherReason() {
      // given
      var order = new PostingRetryOrder(SOME_RETRY_KEY, "Another reason", ALICE_USER);

      // when / then
      assertThatThrownBy(() -> depositPostingRetried().isReplayOf(order))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different Posting retry"
          .formatted(SOME_RETRY_KEY));
    }
  }

  @Nested
  class WhenDroppedAfterItsReturn {

    static Stream<UnassignedDeposit> depositsWhoseReturnWentOut() {
      return Stream.of(returnCompleted(), returnPostingTriggered(), returnPostingFailed(),
        returnPostingTriggered().returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
    }

    static Stream<UnassignedDeposit> depositsWhoseReturnDidNotGoOut() {
      return Stream.of(returnTriggered(), returnFailed(), returnFeePostingTriggered(), returnFeePostingFailed(),
        depositPostingTriggered().depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
    }

    @ParameterizedTest
    @MethodSource("depositsWhoseReturnWentOut")
    void shouldOweAWriteOffOfTheDepositCreditingCustody(UnassignedDeposit deposit) {
      // given
      var dropped = deposit.toBuilder().droppedAt(SOME_DROP_TIME).build();
      var expected = new RecordWriteOff(KEY + ":DROPPED", null, UNASSIGNED_ADDRESS, deposit.amount(),
        LedgerAccount.CUSTODY, UnassignedDeposit.DROPPED_AFTER_RETURN);

      // when
      var actual = dropped.dropLoss();

      // then
      assertThat(actual).contains(expected);
    }

    @ParameterizedTest
    @MethodSource("depositsWhoseReturnDidNotGoOut")
    void shouldOweNothingWhenNoReturnWentOut(UnassignedDeposit deposit) {
      // given
      var dropped = deposit.toBuilder().droppedAt(SOME_DROP_TIME).build();

      // when
      var actual = dropped.dropLoss();

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldOweNothingForAReturnWithNoDrop() {
      // when
      var actual = returnPostingTriggered().dropLoss();

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class StateMachineTable {

    private static final Set<StateMachine.Transition<UnassignedDeposit.Status>> LISTED = Set.of(
      transition(UnassignedDeposit.Status.CONFIRMING, UnassignedDeposit.Status.CONFIRMED),
      transition(UnassignedDeposit.Status.CONFIRMING, UnassignedDeposit.Status.DROPPED),
      transition(UnassignedDeposit.Status.CONFIRMED, UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED,
        UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED),
      transition(UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED, UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED),
      transition(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED, UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED, UnassignedDeposit.Status.RETURN_TRIGGERED),
      transition(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.DROP_POSTING_TRIGGERED, UnassignedDeposit.Status.DROP_POSTING_COMPLETED),
      transition(UnassignedDeposit.Status.DROP_POSTING_TRIGGERED, UnassignedDeposit.Status.DROP_POSTING_FAILED),
      transition(UnassignedDeposit.Status.DROP_POSTING_FAILED, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FAILED, UnassignedDeposit.Status.RETURN_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FAILED, UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED,
        UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED),
      transition(UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED,
        UnassignedDeposit.Status.RETURN_FEE_POSTING_FAILED),
      transition(UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED, UnassignedDeposit.Status.RETURN_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FEE_POSTING_FAILED,
        UnassignedDeposit.Status.RETURN_FEE_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FAILED, UnassignedDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED,
        UnassignedDeposit.Status.DROP_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_TRIGGERED, UnassignedDeposit.Status.RETURN_COMPLETED),
      transition(UnassignedDeposit.Status.RETURN_TRIGGERED, UnassignedDeposit.Status.RETURN_FAILED),
      transition(UnassignedDeposit.Status.RETURN_COMPLETED, UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED),
      transition(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED, UnassignedDeposit.Status.RETURN_POSTING_COMPLETED),
      transition(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED, UnassignedDeposit.Status.RETURN_POSTING_FAILED),
      transition(UnassignedDeposit.Status.RETURN_POSTING_FAILED, UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED));

    private static StateMachine.Transition<UnassignedDeposit.Status> transition(UnassignedDeposit.Status from,
      UnassignedDeposit.Status to) {
      return new StateMachine.Transition<>(from, to);
    }

    @Test
    void shouldListExactlyTheAllowedStatusChanges() {
      // when
      var actual = UnassignedDeposit.STATE_MACHINE.transitions();

      // then
      assertThat(actual).isEqualTo(LISTED);
    }

    @Test
    void shouldRefuseEveryStatusChangeNotListed() {
      // given
      var notListed = new ArrayList<StateMachine.Transition<UnassignedDeposit.Status>>();
      for (var from : UnassignedDeposit.Status.values()) {
        for (var to : UnassignedDeposit.Status.values()) {
          var candidate = transition(from, to);
          if (!LISTED.contains(candidate)) {
            notListed.add(candidate);
          }
        }
      }

      // when
      var refused = notListed.stream().filter(candidate -> refuses(inStatus(candidate.from()), candidate.to()))
        .toList();

      // then
      assertThat(refused).isEqualTo(notListed);
    }

    @Test
    void shouldNameTheDepositAndBothStatusesWhenRefusing() {
      // given
      var deposit = confirmingDeposit();

      // when / then
      assertThatThrownBy(() -> deposit.returnPosted(PostingOutcome.POSTED, SOME_DROP_CLOCK))
        .isInstanceOf(UnassignedDepositStateMachineException.class)
        .hasMessage("Unassigned deposit %s cannot move from CONFIRMING to RETURN_POSTING_COMPLETED"
          .formatted(deposit.publicId()));
    }

    private static UnassignedDeposit inStatus(UnassignedDeposit.Status status) {
      var deposit = returnTriggered();
      var history = new ArrayList<>(deposit.statusHistory());
      history.add(StatusHistory.newStatus(status, UserDetails.SYSTEM_USER, null, SOME_DEPOSIT_CLOCK));
      return deposit.toBuilder().statusHistory(history).build();
    }

    private static boolean refuses(UnassignedDeposit deposit, UnassignedDeposit.Status to) {
      try {
        UnassignedDeposit.STATE_MACHINE.getTransitionAction(deposit, to);
        return false;
      } catch (UnassignedDepositStateMachineException e) {
        return true;
      }
    }
  }

  private static UnassignedDeposit withStatus(UnassignedDeposit deposit, UnassignedDeposit.Status status,
    @Nullable String reason, Clock clock) {
    var history = new ArrayList<>(deposit.statusHistory());
    history.add(StatusHistory.newStatus(status, UserDetails.SYSTEM_USER, reason, clock));
    return deposit.toBuilder().statusHistory(history).build();
  }
}
