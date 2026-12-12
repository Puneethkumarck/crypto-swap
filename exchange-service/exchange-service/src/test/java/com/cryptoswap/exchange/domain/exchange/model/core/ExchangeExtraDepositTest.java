package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.refundedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.firstSeenBy;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.sameAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class ExchangeExtraDepositTest {

  private static final String CLOSE_KEY = "6e2d1f3a-4b5c-4d6e-9f7a-8b9c0d1e2f3a";

  private static List<ExchangeChangeResult> run(Exchange exchange,
    List<Function<Exchange, ExchangeChangeResult>> steps) {
    return new ExchangeStateUpdater().apply(exchange, steps);
  }

  private static Exchange last(Exchange exchange, List<Function<Exchange, ExchangeChangeResult>> steps) {
    return run(exchange, steps).getLast().exchange();
  }

  private static Exchange withPostedRecord(Exchange exchange) {
    var opened = last(exchange, exchange.depositSteps(wrongAssetSeen(12), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));
    var triggered = last(opened, opened.extraDepositDueSteps(EXTRA_TRANSFER_ID,
      SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
    var reference = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return last(triggered,
      triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference, PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN,
        SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDepositOrder closeOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, CLOSE_KEY, null, "Returned by hand", "ops-alice", null,
      SOME_DEPOSIT_TIME, false);
  }

  private static Exchange closed(Exchange exchange, Clock clock) {
    var depositId = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = exchange.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK).exchange();
    return last(ordered,
      ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, clock));
  }

  @Nested
  class WhenAnotherTransferArrivesWhileTheDepositConfirms {

    @Test
    void shouldRaiseACandidatesConfirmations() {
      // given
      var withCandidate = last(confirmingExchange(), confirmingExchange().depositSteps(sameAssetSeen(1),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(withCandidate, withCandidate.depositSteps(sameAssetSeen(3), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.depositCandidates()).isEqualTo(List.of(sameAssetSeen(3)));
      assertThat(withCandidate.depositSteps(sameAssetSeen(1), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_DEPOSIT_CLOCK)).isEmpty();
    }

    @Test
    void shouldOpenARecordForEachCandidateWhenTheDepositConfirms() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();

      // when
      var actual = run(withCandidate, withCandidate.depositSteps(seenDeposit(2), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      var confirmed = actual.getLast().exchange();
      assertThat(confirmed.depositCandidates()).isEmpty();
      assertThat(confirmed.extraDeposits()).isEqualTo(List.of(firstSeenBy(withCandidate, sameAssetSeen(1))));
      assertThat(confirmed.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(confirmed.ownStatus()).isNotEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID),
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING, SOME_DEPOSIT_TIME));
    }

    @Test
    void shouldTakeACandidateAsTheDepositAfterADrop() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();
      var waiting = last(withCandidate, withCandidate.dropSteps(SOME_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(waiting, waiting.depositSteps(sameAssetSeen(1), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.depositCandidates()).isEmpty();
      assertThat(Objects.requireNonNull(actual.deposit()).transferId()).isEqualTo(EXTRA_TRANSFER_ID);
      assertThat(actual.extraDeposits()).isEmpty();
    }

    @Test
    void shouldForgetACandidateThatDrops() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();

      // when
      var actual = last(withCandidate, withCandidate.dropSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(withCandidate.toBuilder().depositCandidates(List.of()).build());
    }
  }

  @Nested
  class Overlay {

    @Test
    void shouldReadVerifyingWithTheIrregularReasonWhileARecordIsOpen() {
      // when
      var actual = withPostedRecord(createdExchange());

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.ownStatus()).isEqualTo(Exchange.Status.WAITING);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.IRREGULAR_DEPOSIT);
      assertThat(actual.openExtraDeposits()).isEqualTo(1);
    }

    @Test
    void shouldPublishTheOwnStatusAgainWhenTheLastRecordCloses() {
      // given
      var open = withPostedRecord(createdExchange());
      var depositId = open.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = open.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.WAITING, SOME_DEPOSIT_TIME)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.WAITING);
      assertThat(actual.getLast().exchange().verifyingReason()).isNull();
    }

    @Test
    void shouldNotReadVerifyingForADepositBelowTheMinimum() {
      // given
      var small = new SeenDeposit(EXTRA_TRANSFER_ID, "0xsmall", cryptoAmount("0.001", Asset.ETH), 0);

      // when
      var actual = run(createdExchange(), createdExchange().depositSteps(small, REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.WAITING);
    }

    @Test
    void shouldSignalTheRecordOnAnOrderAndNotOnARepeat() {
      // given
      var open = withPostedRecord(createdExchange());
      var depositId = open.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = open.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK);

      // when
      var actual = ordered.exchange().orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(ordered.event()).isEqualTo(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      assertThat(actual).isEqualTo(new ExchangeChangeResult(ordered.exchange(), null));
    }
  }

  @Nested
  class ClosedThenDropped {

    private static final String PREFIX = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);

    private static ExtraDepositPostingRequested dropPosting(String reference) {
      return new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, reference, ExtraDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, cryptoAmount("1.25", Asset.ETH)),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, cryptoAmount("1.25", Asset.ETH))));
    }

    private static Exchange dropped(Exchange closed) {
      return last(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
    }

    private static Exchange refused(Exchange dropped) {
      return last(dropped, dropped.extraDepositPostedSteps(EXTRA_TRANSFER_ID, PREFIX + ":DROPPED:1",
        PostingOutcome.REFUSED, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
    }

    @Test
    void shouldRequestTheReversalWithNoWorkflowSignalAndTheStatusUnchanged() {
      // given
      var closed = closed(withPostedRecord(createdExchange()), SOME_DEPOSIT_CLOCK);

      // when
      var actual = run(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(dropPosting(PREFIX + ":DROPPED:1")));
      assertThat(actual.getLast().exchange().status()).isEqualTo(closed.status());
    }

    @ParameterizedTest
    @EnumSource(value = PostingOutcome.class)
    void shouldKeepTheStatusThroughTheReversalsResult(PostingOutcome outcome) {
      // given
      var dropped = dropped(closed(withPostedRecord(createdExchange()), SOME_DEPOSIT_CLOCK));

      // when
      var actual = run(dropped, dropped.extraDepositPostedSteps(EXTRA_TRANSFER_ID, PREFIX + ":DROPPED:1", outcome,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList()).isEmpty();
      assertThat(actual.getLast().exchange().status()).isEqualTo(dropped.status());
    }

    @Test
    void shouldCarryOutTheRetryOfARefusedReversalAtOnce() {
      // given
      var refused = refused(dropped(closed(withPostedRecord(createdExchange()), SOME_DEPOSIT_CLOCK)));
      var depositId = refused.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var retry = new ExtraDepositOrder(ExtraDepositOrderKind.RETRY, "closed-retry", null, "Ledger fixed",
        "ops-alice", null, SOME_DEPOSIT_TIME, false);

      var ordered = refused.orderExtraDeposit(depositId, retry, SOME_DEPOSIT_CLOCK);

      // when
      var actual = run(ordered.exchange(), ordered.exchange().closedExtraDepositDueSteps(depositId,
        SOME_DEPOSIT_CLOCK));

      // then
      assertThat(ordered.event()).isNull();
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(dropPosting(PREFIX + ":DROPPED:2")));
      assertThat(actual.getLast().exchange().requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.getLast().exchange().requireExtraDeposit(EXTRA_TRANSFER_ID).pendingOrder()).isEmpty();
    }

    @Test
    void shouldCarryOutNothingAtOnceForARecordNotClosed() {
      // given
      var posted = withPostedRecord(createdExchange());
      var depositId = posted.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();

      // when
      var actual = posted.closedExtraDepositDueSteps(depositId, SOME_DEPOSIT_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }
  }

  @Nested
  class AddressHoldAndRelease {

    @Test
    void shouldHoldTheAddressForAnOpenRecordAtTheCooldownsEnd() {
      // given
      var cooling = withPostedRecord(finishedCoolingExchange());

      // when
      var actual = cooling.releaseAddress(SOME_COOLDOWN_END_CLOCK);

      // then
      var cooldown = Objects.requireNonNull(actual.exchange().depositAddressCooldown());
      assertThat(actual.event()).isNull();
      assertThat(cooldown.heldBy()).isEqualTo(EXTRA_TRANSFER_ID);
      assertThat(cooldown.isReleased()).isFalse();
    }

    @Test
    void shouldReleaseTheHeldAddressWhenTheLastRecordClosesAfterTheCooldown() {
      // given
      var held = withPostedRecord(finishedCoolingExchange()).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      var depositId = held.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = held.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));

      // then
      var cooldown = Objects.requireNonNull(actual.getLast().exchange().depositAddressCooldown());
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(cooldown.releasedAt()).isEqualTo(SOME_COOLDOWN_END);
    }

    @Test
    void shouldKeepTheHeldAddressWhileAnotherRecordIsStillOpen() {
      // given
      var held = withPostedRecord(finishedCoolingExchange()).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      var other = new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH, cryptoAmount("0.5", Asset.ETH), 0);
      var twoOpen = last(held, held.depositSteps(other, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_END_CLOCK));
      var depositId = twoOpen.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = twoOpen.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .doesNotContain(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(Objects.requireNonNull(actual.getLast().exchange().depositAddressCooldown()).isReleased()).isFalse();
      assertThat(actual.getLast().exchange().openExtraDeposits()).isEqualTo(1);
    }

    @Test
    void shouldKeepTheAddressWhenARecordClosesBeforeTheCooldownEnds() {
      // when
      var actual = closed(withPostedRecord(finishedCoolingExchange()), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(Objects.requireNonNull(actual.depositAddressCooldown()).isReleased()).isFalse();
      assertThat(actual.canReleaseHeldAddress(SOME_COOLDOWN_END)).isFalse();
    }

    @Test
    void shouldNeverReleaseAnAddressHeldForATransferWithNoRecord() {
      // when
      var actual = addressKeptExchange().canReleaseHeldAddress(SOME_COOLDOWN_END);

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class ClosedWhileConfirming {

    private static final String PREFIX = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);

    static Stream<SeenDeposit> unconfirmedRecords() {
      return Stream.of(wrongAssetSeen(0), sameAssetSeen(0));
    }

    private static Exchange openedOn(Exchange exchange, SeenDeposit seen) {
      return last(exchange, exchange.depositSteps(seen, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange held(SeenDeposit seen) {
      return openedOn(finishedCoolingExchange(), seen).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
    }

    private static ExchangeChangeResult ordered(Exchange exchange, Clock clock) {
      var depositId = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      return exchange.orderExtraDeposit(depositId, closeOrder(), clock);
    }

    private static List<ExchangeChangeResult> closing(Exchange exchange) {
      var ordered = ordered(exchange, SOME_COOLDOWN_END_CLOCK).exchange();
      return run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));
    }

    private static Exchange closedConfirming(SeenDeposit seen) {
      return closing(held(seen)).getLast().exchange();
    }

    private static List<StateChangedEvent> events(List<ExchangeChangeResult> changes) {
      return changes.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList();
    }

    private static SeenDeposit confirmedAs(SeenDeposit seen) {
      return new SeenDeposit(seen.transferId(), seen.transactionHash(), seen.amount(), 12);
    }

    @Test
    void shouldRefuseACloseOfAConfirmingRecordBeforeTheCooldownHasEnded() {
      // given
      var opened = openedOn(finishedCoolingExchange(), wrongAssetSeen(0));

      // when / then
      assertThatThrownBy(() -> ordered(opened, SOME_COOLDOWN_START_CLOCK))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class);
    }

    @Test
    void shouldRefuseACloseOfAConfirmingRecordWhileTheCooldownHasNotStarted() {
      // given
      var opened = openedOn(payingOutExchange(), wrongAssetSeen(0));

      // when / then
      assertThatThrownBy(() -> ordered(opened, SOME_COOLDOWN_END_CLOCK))
        .isExactlyInstanceOf(ExtraDepositNotActionableException.class);
    }

    @Test
    void shouldTakeACloseOfAConfirmingRecordOnceTheAddressIsReleased() {
      // given
      var released = finishedCoolingExchange().releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      var opened = openedOn(released, wrongAssetSeen(0));

      // when
      var actual = ordered(opened, SOME_COOLDOWN_END_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
    }

    @Test
    void shouldCloseAnIrregularRecordAndReleaseTheAddressHeldForIt() {
      // given
      var held = held(wrongAssetSeen(0));

      // when
      var actual = closing(held);

      // then
      var exchange = actual.getLast().exchange();
      assertThat(events(actual)).isEqualTo(List.of(new ExchangeStatusChanged(SOME_EXCHANGE_ID,
        Exchange.Status.FINISHED, SOME_COOLDOWN_END), new DepositAddressReleaseRequested(SOME_EXCHANGE_ID)));
      assertThat(List.of(exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState(),
        exchange.openExtraDeposits(), Objects.requireNonNull(exchange.depositAddressCooldown()).releasedAt()))
        .isEqualTo(List.of(ExtraDeposit.Status.CLOSED, 0, SOME_COOLDOWN_END));
    }

    @Test
    void shouldCloseACooldownRecordWithoutMovingTheCooldownsEnd() {
      // given
      var held = held(sameAssetSeen(0));

      // when
      var actual = closing(held);

      // then
      var exchange = actual.getLast().exchange();
      var cooldown = Objects.requireNonNull(exchange.depositAddressCooldown());
      assertThat(events(actual)).isEqualTo(List.of(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID)));
      assertThat(List.of(cooldown.endsAt(), cooldown.releasedAt())).isEqualTo(List.of(SOME_COOLDOWN_END,
        SOME_COOLDOWN_END));
      assertThat(exchange.extraDepositStep(EXTRA_TRANSFER_ID, new PostingTimeout(Duration.ofMinutes(5)),
        new RefundTimeout(Duration.ofHours(2)), new ScreeningTimeout(Duration.ofMinutes(30)), SOME_HOLDING_MOVE_DELAY))
        .isEqualTo(ExtraDepositStep.SETTLED);
    }

    @ParameterizedTest
    @MethodSource("unconfirmedRecords")
    void shouldRequestOnlyTheDepositPostingOnALateConfirmation(SeenDeposit seen) {
      // given
      var closed = closedConfirming(seen);

      // when
      var actual = run(closed, closed.depositSteps(confirmedAs(seen), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_END_CLOCK));

      // then
      assertThat(events(actual)).isEqualTo(List.of(new ExtraDepositPostingRequested(SOME_EXCHANGE_ID,
        PREFIX + ":DEPOSIT:1", ExtraDeposit.DEPOSIT_RECEIVED, List.of(
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, seen.amount()),
          new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, seen.amount())))));
      assertThat(actual.getLast().exchange().depositAddressCooldown()).isEqualTo(closed.depositAddressCooldown());
    }

    @ParameterizedTest
    @MethodSource("unconfirmedRecords")
    void shouldNeitherHoldTheAddressNorChangeTheStatusOnceTheReopenedPostingIsRecorded(SeenDeposit seen) {
      // given
      var closed = closedConfirming(seen);
      var reopened = last(closed, closed.depositSteps(confirmedAs(seen), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_END_CLOCK));

      // when
      var actual = run(reopened, reopened.extraDepositPostedSteps(EXTRA_TRANSFER_ID, PREFIX + ":DEPOSIT:1",
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));

      // then
      var exchange = actual.getLast().exchange();
      assertThat(events(actual)).isEmpty();
      assertThat(List.of(exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState(), exchange.status(),
        exchange.depositAddressCooldown())).isEqualTo(List.of(ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED,
          closed.status(), closed.depositAddressCooldown()));
    }

    @Test
    void shouldDropARecordClosedWhileConfirmingWithoutPublishing() {
      // given
      var closed = closedConfirming(wrongAssetSeen(0));

      // when
      var actual = run(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));

      // then
      assertThat(events(actual)).isEmpty();
      assertThat(actual.getLast().exchange().requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.DROPPED);
    }
  }

  @Nested
  class CooldownDeposits {

    private static final CryptoAmount BTC_FEE = cryptoAmount("0.0001", Asset.BTC);
    private static final String REFUND_HASH = "8b0d2f4a6c8e0b2d4f6a8c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f1a3c5e7f9b";
    private static final Clock DAY_THREE = Clock.offset(SOME_COOLDOWN_START_CLOCK, Duration.ofDays(3));

    private static Exchange opened(Exchange exchange) {
      return last(exchange, exchange.depositSteps(sameAssetSeen(12), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange due(Exchange exchange, Clock clock) {
      return last(exchange, exchange.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, clock));
    }

    private static Exchange refundSent(Exchange exchange, RefundFeeQuote fee, Clock clock) {
      var asked = due(exchange, clock);
      return last(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), ScreeningDecision.PROCEED,
        fee, SOME_ADDRESS_COOLDOWN, clock));
    }

    private static String awaited(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    }

    private static Exchange posted(Exchange exchange) {
      var triggered = due(opened(exchange), SOME_COOLDOWN_START_CLOCK);
      return last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange screening(Exchange exchange) {
      return due(posted(exchange), SOME_COOLDOWN_START_CLOCK);
    }

    private static Exchange screened(Exchange exchange, ScreeningDecision decision) {
      var asked = screening(exchange);
      return last(asked,
        asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), decision, RefundFeeQuote.NOT_READ,
          SOME_ADDRESS_COOLDOWN,
          SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange refundTriggered(Exchange exchange) {
      return refundSent(screened(exchange, ScreeningDecision.PROCEED), RefundFeeQuote.of(BTC_FEE),
        SOME_COOLDOWN_START_CLOCK);
    }

    private static Exchange refundPosted(Exchange exchange, Clock clock) {
      var triggered = refundTriggered(exchange);
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, REFUND_HASH, null), clock));
      return last(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, clock));
    }

    private static ExtraDeposit record(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID);
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeExtraDepositTest#doneExchanges")
    void shouldOpenACooldownRecordWithTheOwnStatusUnchanged(Exchange done) {
      // when
      var actual = opened(done);

      // then
      assertThat(record(actual).kind()).isEqualTo(ExtraDeposit.Kind.COOLDOWN);
      assertThat(actual.status()).isEqualTo(done.ownStatus());
      assertThat(actual.verifyingReason()).isNull();
      assertThat(actual.openExtraDeposits()).isZero();
      assertThat(record(actual).keepsTheAddress()).isTrue();
    }

    @Test
    void shouldOpenAnIrregularRecordForAnotherAssetDuringTheCooldown() {
      // when
      var actual = last(finishedCoolingExchange(), finishedCoolingExchange().depositSteps(wrongAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual).kind()).isEqualTo(ExtraDeposit.Kind.IRREGULAR);
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
    }

    @Test
    void shouldKeepARecordIrregularWhenTheExchangeFinishesAfterIt() {
      // given
      var sending = last(payingOutExchange(), payingOutExchange().depositSteps(sameAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = sending.requireExtraDeposit(EXTRA_TRANSFER_ID).kind();

      // then
      assertThat(actual).isEqualTo(ExtraDeposit.Kind.IRREGULAR);
    }

    @Test
    void shouldTakeADepositInsideTheLateWindowAsTheExchangesOwn() {
      // when
      var actual = expiredExchange().fitOf(sameAssetSeen(0));

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldRequestTheScreeningOnceThePostingIsRecorded() {
      // given
      var posted = posted(finishedCoolingExchange());

      // when
      var actual = run(posted, posted.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var prefix = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.SCREENING_TRIGGERED);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new DepositScreeningRequested(SOME_EXCHANGE_ID, prefix + ":SCREENING:1",
          posted.depositAddress(), EXTRA_TRANSACTION_HASH, sameAssetSeen(12).amount()));
      assertThat(actual.getLast().exchange().extraDepositStep(EXTRA_TRANSFER_ID,
        new PostingTimeout(Duration.ofMinutes(5)), new RefundTimeout(Duration.ofHours(2)),
        new ScreeningTimeout(Duration.ofMinutes(30)), SOME_HOLDING_MOVE_DELAY))
        .isEqualTo(ExtraDepositStep.waitingFor(new ResultWait(prefix + ":SCREENING:1", Duration.ofMinutes(30))));
    }

    private static Exchange refundScreeningStopped(Exchange exchange) {
      var asked = due(screened(exchange, ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);
      return last(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), ScreeningDecision.REFUSE,
        RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
    }

    @Test
    void shouldLetAnotherRefundAddressBeSetOnlyOnceTheRefundScreeningStopped() {
      // given
      var asked = due(screened(finishedCoolingExchange(), ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);

      // when
      var actual = refundScreeningStopped(finishedCoolingExchange());

      // then
      assertThat(asked.refundAddressSettable()).isFalse();
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_FAILED);
      assertThat(actual.refundAddressSettable()).isTrue();
      assertThat(actual.awaitsRefundAddress()).isFalse();
    }

    @Test
    void shouldLetAnotherRefundAddressBeSetOnceTheRefundScreeningTimedOut() {
      // given
      var asked = due(screened(finishedCoolingExchange(), ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);

      // when
      var actual = asked.extraDepositTimedOut(EXTRA_TRANSFER_ID, awaited(asked)).exchange();

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(actual.refundAddressSettable()).isTrue();
    }

    @Test
    void shouldTellARecordInTheRefundScreeningOfAnotherAddress() {
      // given
      var stopped = refundScreeningStopped(finishedCoolingExchange());
      var asked = due(screened(finishedCoolingExchange(), ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);

      // when
      var actual = List.of(stopped, asked).stream()
        .map(
          each -> each.extraDepositsToldOfRefundAddress(each.toBuilder().refundAddress(OTHER_REFUND_ADDRESS).build()))
        .toList();

      // then
      assertThat(actual).allSatisfy(told -> assertThat(told)
        .containsExactly(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID)));
      assertThat(stopped.extraDepositsToldOfRefundAddress(stopped)).isEmpty();
    }

    @Test
    void shouldScreenTheOperatorsAddressForAStoppedRefund() {
      // given
      var stopped = refundScreeningStopped(finishedCoolingExchange()).toBuilder()
        .refundAddress(OTHER_REFUND_ADDRESS).build();

      // when
      var actual = run(stopped, stopped.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN,
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new AddressScreeningRequested(SOME_EXCHANGE_ID,
          awaited(actual.getLast().exchange()), Asset.BTC, OTHER_REFUND_ADDRESS));
      assertThat(awaited(actual.getLast().exchange())).endsWith(":ADDRESS:2");
    }

    @Test
    void shouldScreenTheRefundAddressBeforeTheRefundOnceTheDepositIsScreened() {
      // given
      var screened = screened(finishedCoolingExchange(), ScreeningDecision.PROCEED);

      // when
      var actual = run(screened, screened.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var after = actual.getLast().exchange();
      assertThat(record(after).getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(record(after).depositReturn()).isNull();
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new AddressScreeningRequested(SOME_EXCHANGE_ID, awaited(after), Asset.BTC,
          SOME_REFUND_ADDRESS));
      assertThat(awaited(after)).endsWith(":ADDRESS:1");
      assertThat(after.status()).isEqualTo(Exchange.Status.FINISHED);
    }

    @Test
    void shouldRefundTheDepositLessTheFeeToTheRefundAddressOnceItIsScreened() {
      // given
      var screening = due(screened(finishedCoolingExchange(), ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);

      // when
      var actual = run(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(screening),
        ScreeningDecision.PROCEED, RefundFeeQuote.of(BTC_FEE), SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var refund = Objects.requireNonNull(record(actual.getLast().exchange()).depositReturn());
      assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(refund.amount()).isEqualTo(cryptoAmount("0.2999", Asset.BTC));
      assertThat(refund.withheld()).isEqualTo(BTC_FEE);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, awaited(actual.getLast().exchange()),
          EXTRA_TRANSFER_ID, screening.depositAddress(), SOME_REFUND_ADDRESS, cryptoAmount("0.2999", Asset.BTC)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.FINISHED);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldStopAHeldOrRefusedDepositKeepingTheAddress(ScreeningDecision decision) {
      // when
      var actual = screened(finishedCoolingExchange(), decision);

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
      assertThat(record(actual).keepsTheAddress()).isTrue();
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.ownStatus()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.DEPOSIT_REVIEW);
      assertThat(actual.openExtraDeposits()).isZero();
      assertThat(actual.overlaidExtraDeposits()).isEqualTo(1);
      assertThat(record(actual).isReturnable()).isFalse();
    }

    @Test
    void shouldPublishVerifyingWhenAHoldPutsTheDepositUnderReview() {
      // given
      var asked = screening(finishedCoolingExchange());

      // when
      var actual = run(asked,
        asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), ScreeningDecision.HOLD,
          RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN,
          SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING,
          SOME_COOLDOWN_START_CLOCK.instant()));
    }

    private static CooldownReviewAction review(CooldownReviewAction.Kind kind, String reference, boolean rescreened) {
      return new CooldownReviewAction(kind, "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c", "Checked by compliance",
        "ops-alice", reference, rescreened, null, SOME_COOLDOWN_START_CLOCK.instant());
    }

    @Test
    void shouldSignalTheWorkflowOnAReviewAndStayUnderReview() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var reference = record(held).heldScreeningReference().orElseThrow();

      // when
      var actual = run(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.REFUND, reference, false), SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      assertThat(record(actual.getLast().exchange()).getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.VERIFYING);
    }

    @Test
    void shouldReadTheOwnStatusAgainOnceAReviewedRefundIsPosted() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var decided = last(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.REFUND, record(held).heldScreeningReference().orElseThrow(), false),
        SOME_COOLDOWN_START_CLOCK));
      var triggered = refundSent(decided, RefundFeeQuote.of(BTC_FEE), SOME_COOLDOWN_START_CLOCK);
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, REFUND_HASH, null), SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = run(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(Objects.requireNonNull(record(triggered).depositReturn()).destinationAddress())
        .isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED,
          SOME_COOLDOWN_START_CLOCK.instant()));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(actual.getLast().exchange().verifyingReason()).isNull();
    }

    @Test
    void shouldKeepAKeptDepositUnderReview() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.REFUSE);

      // when
      var actual = last(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.KEEP, record(held).heldScreeningReference().orElseThrow(), false),
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.DEPOSIT_REVIEW);
      assertThat(actual.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN,
        SOME_COOLDOWN_START_CLOCK)).isEmpty();
    }

    @Test
    void shouldWaitInRefundPendingWithoutARefundAddressOnFile() {
      // given
      var screened = screened(finishedCoolingExchange(), ScreeningDecision.PROCEED).toBuilder().refundAddress(null)
        .build();

      // when
      var actual = run(screened, screened.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_ADDRESS_MISSING);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExchangeStatusChanged(screened.publicId(), Exchange.Status.REFUND_PENDING,
          SOME_COOLDOWN_START_CLOCK.instant()));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.REFUND_PENDING);
      assertThat(record(actual.getLast().exchange()).isReturnable()).isTrue();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeExtraDepositTest#unusableFees")
    void shouldStopWhenNoFeeBelowTheAmountIsKnown(RefundFeeQuote fee) {
      // given
      var screening = due(screened(finishedCoolingExchange(), ScreeningDecision.PROCEED), SOME_COOLDOWN_START_CLOCK);

      // when
      var actual = run(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(screening),
        ScreeningDecision.PROCEED, fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_UNAVAILABLE);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList()).isEmpty();
    }

    @Test
    void shouldRestartTheCooldownWhenTheRefundIsPosted() {
      // when
      var actual = refundPosted(finishedCoolingExchange(), DAY_THREE);

      // then
      var cooldown = Objects.requireNonNull(actual.depositAddressCooldown());
      assertThat(record(actual).isSettled()).isTrue();
      assertThat(cooldown.endsAt()).isEqualTo(DAY_THREE.instant().plus(Duration.ofDays(7)));
      assertThat(cooldown.isReleased()).isFalse();
      assertThat(actual.extraDepositStep(EXTRA_TRANSFER_ID, new PostingTimeout(Duration.ofMinutes(5)),
        new RefundTimeout(Duration.ofHours(2)), new ScreeningTimeout(Duration.ofMinutes(30)), SOME_HOLDING_MOVE_DELAY))
        .isEqualTo(ExtraDepositStep.settledReleasingAt(cooldown.endsAt()));
    }

    @Test
    void shouldReleaseTheAddressAtTheRestartedEnd() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var end = Objects.requireNonNull(restarted.depositAddressCooldown()).endsAt();

      // when
      var actual = restarted.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual.event()).isEqualTo(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).releasedAt()).isEqualTo(end);
      assertThat(actual.exchange().releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC)).event())
        .isNull();
    }

    @Test
    void shouldLeaveTheReleaseToTheLaterRecordWhenTheEndMovedAgain() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var end = Objects.requireNonNull(restarted.depositAddressCooldown()).endsAt();
      var later = restarted.toBuilder().depositAddressCooldown(restarted.depositAddressCooldown()
        .restartedUntil(end.plus(Duration.ofDays(1)))).build();

      // when
      var actual = later.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(later, null));
    }

    @Test
    void shouldHoldTheAddressForAnIrregularRecordStillOpenAtTheRestartedEnd() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var other = new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH, cryptoAmount("0.5", Asset.ETH), 0);
      var withOpen = last(restarted, restarted.depositSteps(other, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        DAY_THREE));
      var end = Objects.requireNonNull(withOpen.depositAddressCooldown()).endsAt();

      // when
      var actual = withOpen.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual.event()).isNull();
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).heldBy())
        .isEqualTo("transfer-still-open");
      var held = actual.exchange();
      var depositId = held.requireExtraDeposit("transfer-still-open").publicId();
      var confirmed = last(held, held.depositSteps(new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH,
        cryptoAmount("0.5", Asset.ETH), 12), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        Clock.fixed(end,
          ZoneOffset.UTC)));
      var triggered = last(confirmed, confirmed.extraDepositDueSteps("transfer-still-open",
        SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      var posted = last(triggered, triggered.extraDepositPostedSteps("transfer-still-open",
        triggered.requireExtraDeposit("transfer-still-open").awaitedReference().orElseThrow(),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      var ordered = posted.orderExtraDeposit(depositId, closeOrder(), SOME_DEPOSIT_CLOCK).exchange();
      var closed = run(ordered, ordered.extraDepositDueSteps("transfer-still-open",
        SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      assertThat(closed.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldHoldTheAddressAtTheCooldownsEndForARecordStillScreening() {
      // given
      var screening = screening(finishedCoolingExchange());

      // when
      var actual = screening.releaseAddress(SOME_COOLDOWN_END_CLOCK);

      // then
      assertThat(actual.event()).isNull();
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).heldBy())
        .isEqualTo(EXTRA_TRANSFER_ID);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"PROCEED", "HOLD"})
    void shouldReverseThePostingOfADepositDroppedAfterScreening(ScreeningDecision decision) {
      // given
      var screened = screened(finishedCoolingExchange(), decision);
      var dropped = last(screened, screened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = run(dropped, dropped.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var prefix = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .anyMatch(event -> event instanceof ExtraDepositPostingRequested posting
          && posting.reference().equals(prefix + ":DROPPED:1"));
    }

    @Test
    void shouldNotRestartTheCooldownForARecordDroppedBeforeItsPosting() {
      // given
      var opened = last(finishedCoolingExchange(), finishedCoolingExchange().depositSteps(sameAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = last(opened, opened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, DAY_THREE));

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.DROPPED);
      assertThat(actual.depositAddressCooldown()).isEqualTo(finishedCoolingExchange().depositAddressCooldown());
    }
  }

  @Nested
  class RefundPending {

    private static final CryptoAmount BTC_FEE = cryptoAmount("0.0001", Asset.BTC);
    private static final String MOVE_HASH = "4c6e8a0b2d4f6a8c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f1a3c5e7f9b1d3f5a";
    private static final String CLAIM_HASH = "9d1f3b5d7f9a1c3e5b7d9f1a3c5e7b9d1f3a5c7e9b1d3f5a7c9e1b3d5f7a9c1e";
    private static final IdempotencyKey GUEST_KEY = new IdempotencyKey(
      UUID.fromString("1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d"));
    private static final Clock WAKE = Clock.offset(SOME_COOLDOWN_START_CLOCK, Duration.ofDays(7));
    private static final String PREFIX = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);

    private static Exchange due(Exchange exchange, Clock clock) {
      return last(exchange, exchange.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, clock));
    }

    private static Exchange refundSent(Exchange exchange, RefundFeeQuote fee, Clock clock) {
      var asked = due(exchange, clock);
      return last(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), ScreeningDecision.PROCEED,
        fee, SOME_ADDRESS_COOLDOWN, clock));
    }

    private static String awaited(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    }

    private static ExtraDeposit record(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID);
    }

    private static Exchange waiting() {
      var cooling = finishedCoolingExchange().toBuilder().refundAddress(null).build();
      var opened = last(cooling, cooling.depositSteps(sameAssetSeen(12), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK));
      var triggered = due(opened, SOME_COOLDOWN_START_CLOCK);
      var posted = last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
      var asked = due(posted, SOME_COOLDOWN_START_CLOCK);
      var screened = last(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked),
        ScreeningDecision.PROCEED, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
      return due(screened, SOME_COOLDOWN_START_CLOCK);
    }

    private static List<ExchangeChangeResult> woken(Exchange exchange, RefundFeeQuote fee) {
      return run(exchange, exchange.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID, fee, SOME_ADDRESS_COOLDOWN,
        WAKE));
    }

    private static Exchange moveTriggered() {
      return woken(waiting(), RefundFeeQuote.of(BTC_FEE)).getLast().exchange();
    }

    private static Exchange moved() {
      return movedFrom(waiting());
    }

    private static Exchange movedFrom(Exchange waiting) {
      var triggered = woken(waiting, RefundFeeQuote.of(BTC_FEE)).getLast().exchange();
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, MOVE_HASH, null), WAKE));
      return last(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, WAKE));
    }

    private static Exchange claimTriggered() {
      var addressed = moved().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();
      return refundSent(addressed, RefundFeeQuote.of(BTC_FEE), WAKE);
    }

    private static List<StateChangedEvent> events(List<ExchangeChangeResult> results) {
      return results.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList();
    }

    private static ExtraDepositStep stepOf(Exchange exchange) {
      return exchange.extraDepositStep(EXTRA_TRANSFER_ID, new PostingTimeout(Duration.ofMinutes(5)),
        new RefundTimeout(Duration.ofHours(2)), new ScreeningTimeout(Duration.ofMinutes(30)),
        SOME_HOLDING_MOVE_DELAY);
    }

    @Test
    void shouldWakeOnceTheHoldingMoveDelayHasPassed() {
      // when
      var actual = stepOf(waiting());

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.waitingUntil(WAKE.instant()));
    }

    @Test
    void shouldNotHoldLaterAddressesForAFailedMoveThatWasClosed() {
      // given
      var failed = woken(waiting(), RefundFeeQuote.REFUSED).getLast().exchange();
      var ordered = failed.orderExtraDeposit(record(failed).publicId(), closeOrder(), SOME_DEPOSIT_CLOCK).exchange();
      var closed = due(ordered, WAKE);

      // when
      var actual = closed.lateClaim();

      // then
      assertThat(record(closed).getCurrentState()).isEqualTo(ExtraDeposit.Status.CLOSED);
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotWakeWhileAnOperatorOrderIsPending() {
      // given
      var waiting = waiting();
      var ordered = waiting.orderExtraDeposit(record(waiting).publicId(), closeOrder(), SOME_DEPOSIT_CLOCK).exchange();

      // when
      var actual = stepOf(ordered);

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
    }

    @Test
    void shouldCountTheWaitingDepositUnderRefundPending() {
      // when
      var actual = waiting();

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.REFUND_PENDING);
      assertThat(actual.ownStatus()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(actual.refundPendingExtraDeposits()).isEqualTo(1);
      assertThat(record(actual).awaitingAddressSince())
        .isEqualTo(SOME_COOLDOWN_START_CLOCK.instant().truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    void shouldLetVerifyingWinOverRefundPending() {
      // given
      var waiting = waiting();

      // when
      var another = new SeenDeposit("transfer-another-asset", EXTRA_TRANSACTION_HASH,
        cryptoAmount("1.25", Asset.ETH), 0);
      var actual = last(waiting, waiting.depositSteps(another, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
    }

    @Test
    void shouldRequestTheMoveToTheHoldingWalletLessTheFee() {
      // when
      var actual = woken(waiting(), RefundFeeQuote.of(BTC_FEE));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.HOLDING_MOVE_TRIGGERED);
      assertThat(events(actual)).containsExactly(new HoldingMoveRequested(SOME_EXCHANGE_ID, PREFIX + ":HOLD:1",
        cryptoAmount("0.2999", Asset.BTC)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.REFUND_PENDING);
    }

    @Test
    void shouldScreenTheAddressInsteadOfMovingWhenAnAddressIsOnFileAtTheWakeUp() {
      // given
      var addressed = waiting().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();

      // when
      var actual = woken(addressed, RefundFeeQuote.NOT_READ);

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(events(actual)).containsExactly(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:1",
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldSettleAsNothingToRefundWhenTheDepositCannotPayTwiceTheFee() {
      // when
      var actual = woken(waiting(), RefundFeeQuote.of(cryptoAmount("0.15", Asset.BTC)));

      // then
      var after = actual.getLast().exchange();
      assertThat(record(after).getCurrentState()).isEqualTo(ExtraDeposit.Status.NOTHING_TO_REFUND);
      assertThat(after.status()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(events(actual)).contains(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED,
        WAKE.instant()));
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeExtraDepositTest#unusableFees")
    void shouldFailTheMoveWithoutAUsableFee(RefundFeeQuote fee) {
      // when
      var actual = woken(waiting(), fee).getLast().exchange();

      // then
      assertThat(record(actual).getCurrentState()).isIn(ExtraDeposit.Status.HOLDING_MOVE_FAILED,
        ExtraDeposit.Status.NOTHING_TO_REFUND);
      assertThat(actual.status()).isIn(Exchange.Status.REFUND_PENDING, Exchange.Status.FINISHED);
    }

    @Test
    void shouldReleaseTheAddressHeldForTheDepositOnceTheRestartedCooldownEnds() {
      // given
      var waiting = waiting();
      var firstEnd = Objects.requireNonNull(waiting.depositAddressCooldown()).endsAt();
      var held = waiting.releaseAddressAfterCooldown(firstEnd, Clock.fixed(firstEnd, ZoneOffset.UTC)).exchange();
      var moved = movedFrom(held);
      var restartedEnd = Objects.requireNonNull(moved.depositAddressCooldown()).endsAt();

      // when
      var actual = moved.releaseAddressAfterCooldown(restartedEnd, Clock.fixed(restartedEnd, ZoneOffset.UTC));

      // then
      assertThat(Objects.requireNonNull(held.depositAddressCooldown()).isHeld()).isTrue();
      assertThat(stepOf(moved)).isEqualTo(ExtraDepositStep.waitingUntil(restartedEnd));
      assertThat(actual.event()).isEqualTo(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldLeaveTheReleaseToAnotherDepositThatStillKeepsTheAddress() {
      // given
      var waiting = waiting();
      var firstEnd = Objects.requireNonNull(waiting.depositAddressCooldown()).endsAt();
      var held = waiting.releaseAddressAfterCooldown(firstEnd, Clock.fixed(firstEnd, ZoneOffset.UTC)).exchange();
      var another = new SeenDeposit("transfer-another-asset", EXTRA_TRANSACTION_HASH,
        cryptoAmount("1.25", Asset.ETH), 0);
      var withAnother = last(held, held.depositSteps(another, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = movedFrom(withAnother);

      // then
      assertThat(actual.firstExtraDepositKeepingTheAddress()).map(ExtraDeposit::transferId)
        .contains("transfer-another-asset");
      assertThat(stepOf(actual)).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
    }

    @Test
    void shouldFailTheMoveAndOfferARetryWhenNoFeeIsKnown() {
      // when
      var actual = woken(waiting(), RefundFeeQuote.REFUSED).getLast().exchange();

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_MOVE_FAILED);
      assertThat(record(actual).offersRetry()).isTrue();
      assertThat(record(actual).keepsTheAddress()).isTrue();
      assertThat(actual.status()).isEqualTo(Exchange.Status.REFUND_PENDING);
    }

    @Test
    void shouldPostTheMoveAndLetTheDepositAddressGo() {
      // when
      var actual = moved();

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_POSTING_COMPLETED);
      assertThat(record(actual).keepsTheAddress()).isFalse();
      assertThat(actual.status()).isEqualTo(Exchange.Status.REFUND_PENDING);
      var cooldown = Objects.requireNonNull(actual.depositAddressCooldown());
      assertThat(stepOf(actual)).isEqualTo(ExtraDepositStep.waitingUntil(cooldown.endsAt()));
    }

    @Test
    void shouldAskForTheMovePostingWithTheFeeWithheldAsUnclaimedFunds() {
      // given
      var triggered = moveTriggered();

      // when
      var actual = run(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, MOVE_HASH, null), WAKE));

      // then
      var moved = cryptoAmount("0.2999", Asset.BTC);
      assertThat(events(actual)).contains(new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, PREFIX + ":HELD:1",
        ExtraDeposit.DEPOSIT_MOVED, List.of(
          new PostingEntry(LedgerAccount.HOLDING_WALLET, EntrySide.DEBIT, moved),
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, moved),
          new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.DEBIT, BTC_FEE),
          new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.CREDIT, BTC_FEE))));
    }

    @Test
    void shouldHoldARefundAddressGivenOnceTheMoveWasRequested() {
      // given
      var triggered = moveTriggered();

      // when
      var actual = triggered.giveRefundAddress(SOME_REFUND_ADDRESS, GUEST_KEY);

      // then
      assertThat(actual.exchange().heldRefundAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(actual.exchange().refundAddress()).isNull();
      assertThat(actual.event()).isNull();
      assertThat(triggered.extraDepositsToldOfRefundAddress(actual.exchange())).isEmpty();
    }

    @Test
    void shouldPutTheAddressOnFileAndTellTheWaitingDepositBeforeAnyMove() {
      // given
      var waiting = waiting();

      // when
      var actual = waiting.giveRefundAddress(SOME_REFUND_ADDRESS, GUEST_KEY);

      // then
      assertThat(actual.exchange().refundAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(actual.event()).isNull();
      assertThat(waiting.extraDepositsToldOfRefundAddress(actual.exchange()))
        .containsExactly(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      assertThat(record(refundSent(actual.exchange(), RefundFeeQuote.of(BTC_FEE), WAKE)).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.RETURN_TRIGGERED);
    }

    @Test
    void shouldRefuseARefundAddressWhenNothingWaitsForOne() {
      // when
      var actual = finishedCoolingExchange().toBuilder().refundAddress(null).build().awaitsRefundAddress();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldClaimFromTheHoldingWalletOnceAnAddressIsOnFile() {
      // when
      var actual = claimTriggered();

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_REFUND_TRIGGERED);
      assertThat(Objects.requireNonNull(record(actual).holdingRefund()).amount())
        .isEqualTo(cryptoAmount("0.2998", Asset.BTC));
    }

    @Test
    void shouldScreenTheAddressBeforeTheClaimFromTheHoldingWallet() {
      // given
      var addressed = moved().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();

      // when
      var actual = run(addressed, addressed.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, WAKE));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED);
      assertThat(events(actual)).containsExactly(new AddressScreeningRequested(SOME_EXCHANGE_ID, PREFIX + ":ADDRESS:1",
        Asset.BTC, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldAskForTheClaimFromTheHoldingWalletOnceTheAddressIsScreened() {
      // given
      var addressed = moved().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();
      var screening = due(addressed, WAKE);

      // when
      var actual = run(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, PREFIX + ":ADDRESS:1",
        ScreeningDecision.PROCEED, RefundFeeQuote.of(BTC_FEE), SOME_ADDRESS_COOLDOWN, WAKE));

      // then
      assertThat(events(actual)).containsExactly(new RefundRequested(SOME_EXCHANGE_ID, PREFIX + ":CLAIM:1",
        cryptoAmount("0.2998", Asset.BTC), SOME_REFUND_ADDRESS, true));
    }

    @Test
    void shouldEndRefundPendingOnceTheClaimIsPosted() {
      // given
      var triggered = claimTriggered();
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, CLAIM_HASH, null), WAKE));

      // when
      var actual = run(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, WAKE));

      // then
      var after = actual.getLast().exchange();
      assertThat(record(after).getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_REFUND_POSTING_COMPLETED);
      assertThat(after.status()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(after.refundPendingExtraDeposits()).isZero();
      assertThat(events(actual)).contains(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED,
        WAKE.instant()));
      assertThat(record(after).laterDepositState(true, false)).contains(LaterDepositState.REFUNDED);
      assertThat(record(after).refundSent().map(ExtraDepositHoldingTransfer::transactionHash)).contains(CLAIM_HASH);
    }

    @Test
    void shouldGoBackToTheHoldingWalletWhenAFailedClaimIsRetried() {
      // given
      var triggered = claimTriggered();
      var failed = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.FAILED, null, null), WAKE));

      // when
      var actual = record(failed);

      // then
      assertThat(actual.getCurrentState()).isEqualTo(ExtraDeposit.Status.HOLDING_REFUND_FAILED);
      assertThat(actual.offersRetry()).isTrue();
      assertThat(failed.status()).isEqualTo(Exchange.Status.REFUND_PENDING);
    }

    @Test
    void shouldShowAWaitingDepositToTheGuestAsWantingAnAddress() {
      // when
      var actual = record(waiting()).laterDepositState(false, false);

      // then
      assertThat(actual).contains(LaterDepositState.NO_REFUND_ADDRESS);
    }
  }

  static Stream<Exchange> doneExchanges() {
    return Stream.of(finishedCoolingExchange(), refundedCoolingExchange(), expiredCoolingExchange(),
      payoutPostedExchange());
  }

  static Stream<RefundFeeQuote> unusableFees() {
    return Stream.of(RefundFeeQuote.REFUSED, RefundFeeQuote.of(cryptoAmount("0.3", Asset.BTC)));
  }
}
