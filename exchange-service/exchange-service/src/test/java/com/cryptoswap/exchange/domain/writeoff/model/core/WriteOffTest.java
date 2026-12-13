package com.cryptoswap.exchange.domain.writeoff.model.core;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_KEY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECTION;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECT_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.SECOND_RETRY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_ORIGIN;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.approvedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.firstReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingShortfallWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.postedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedAgainWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.rejectedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedWriteOff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffActionNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffChangeResult;
import com.cryptoswap.exchange.domain.writeoff.model.events.ShortfallWriteOffSettled;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class WriteOffTest {

  private static final List<PostingEntry> ENTRIES = List.of(
    new PostingEntry(LedgerAccount.LOSSES, EntrySide.DEBIT, WRITE_OFF_AMOUNT),
    new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, WRITE_OFF_AMOUNT));

  @Nested
  class Recording {

    @Test
    void shouldRecordAPendingWriteOffWithItsSubjectAmountReasonAndOrigin() {
      // given
      var command = recordWriteOffBuilder().build();

      // when
      var actual = WriteOff.createNew(command, SOME_DEPOSIT_CLOCK);

      // then
      var expected = new WriteOffChangeResult(WriteOff.builder()
        .id(actual.writeOff().id())
        .publicId(actual.writeOff().publicId())
        .version(null)
        .origin(WRITE_OFF_ORIGIN)
        .exchangeId(SOME_EXCHANGE_ID)
        .depositAddress(null)
        .amount(WRITE_OFF_AMOUNT)
        .creditedAccount(LedgerAccount.CUSTODY)
        .reason(WRITE_OFF_REASON)
        .createdAt(SOME_DEPOSIT_CLOCK.instant())
        .orders(List.of())
        .statusHistory(List.of(StatusHistory.newStatus(WriteOff.Status.PENDING, UserDetails.SYSTEM_USER,
          WRITE_OFF_REASON, SOME_DEPOSIT_CLOCK)))
        .build(), null);
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldRecordAWriteOffOfADepositNoExchangeHolds() {
      // when
      var actual = pendingWriteOffOfADepositNoExchangeHolds();

      // then
      assertThat(actual.hasSubject(null, WRITE_OFF_DEPOSIT_ADDRESS)).isTrue();
    }

    @Test
    void shouldGiveEachWriteOffItsOwnPublicId() {
      // when
      var actual = pendingWriteOff().publicId();

      // then
      assertThat(actual).isNotEqualTo(pendingWriteOff().publicId());
    }
  }

  @Nested
  class Postings {

    @Test
    void shouldDebitLossesAndCreditTheCreditedAccount() {
      // when
      var actual = pendingWriteOff().entries();

      // then
      assertThat(actual).isEqualTo(ENTRIES);
    }

    @Test
    void shouldPostUnderTheFixedReferenceFirst() {
      // given
      var writeOff = approvedWriteOff();

      // when
      var actual = writeOff.awaitedReference();

      // then
      assertThat(actual).contains(writeOff.publicId() + ":WRITE_OFF_POSTING_TRIGGERED");
    }

    @Test
    void shouldNumberEachRetry() {
      // given
      var retriedTwice = refusedAgainWriteOff().ordered(SECOND_RETRY, SOME_ACTION_CLOCK).writeOff();

      // when
      var actual = retriedTwice.awaitedReference();

      // then
      assertThat(actual).contains(retriedReference(retriedTwice, 3));
    }

    @Test
    void shouldAwaitNoReferenceOutsidePostingTriggered() {
      // given
      var notAwaiting = List.of(pendingWriteOff(), rejectedWriteOff(), postedWriteOff(), refusedWriteOff());

      // when
      var actual = notAwaiting.stream().map(WriteOff::awaitedReference).toList();

      // then
      assertThat(actual).containsOnly(Optional.empty());
    }

    @Test
    void shouldNameTheSentReferenceOnlyOnceAPostingWasSent() {
      // given
      var publicId = UUID.fromString("7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63");

      // when
      var actual = Stream.of(WriteOff.Status.values())
        .map(status -> WriteOff.sentReferenceOf(publicId, status, 1).orElse("none"))
        .toList();

      // then
      var sent = publicId + ":WRITE_OFF_POSTING_TRIGGERED:2";
      assertThat(actual).containsExactly("none", sent, sent, sent, "none");
    }

    @Test
    void shouldRecogniseOnlyAWriteOffsPostingReference() {
      // given
      var references = List.of(
        "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:WRITE_OFF_POSTING_TRIGGERED",
        "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:WRITE_OFF_POSTING_TRIGGERED:2",
        "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:WRITE_OFF_POSTING_TRIGGERED:0",
        "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:DEPOSIT_POSTING_TRIGGERED",
        "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:X0123456789:WRITE_OFF_POSTING_TRIGGERED",
        "0123456789abcdef0123456789abcdef01234567:WRITE_OFF_POSTING_TRIGGERED");

      // when
      var actual = references.stream().map(WriteOff::isPostingReference).toList();

      // then
      assertThat(actual).containsExactly(true, true, false, false, false, false);
    }

    @Test
    void shouldReadTheWriteOffsIdFromItsReference() {
      // given
      var writeOff = retriedWriteOff();

      // when
      var actual = WriteOff.publicIdOfReference(retriedReference(writeOff, 2));

      // then
      assertThat(actual).isEqualTo(writeOff.publicId());
    }

    @Test
    void shouldRefuseToReadAnIdFromAnotherReference() {
      // when / then
      assertThatThrownBy(() -> WriteOff.publicIdOfReference("deposit-received"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Not a write-off's Posting reference: deposit-received");
    }
  }

  @Nested
  class Orders {

    @Test
    void shouldRequestThePostingWhenApproved() {
      // given
      var pending = pendingWriteOff();

      // when
      var actual = pending.ordered(APPROVAL, SOME_ACTION_CLOCK);

      // then
      var history = new ArrayList<>(pending.statusHistory());
      history.add(StatusHistory.newStatus(WriteOff.Status.POSTING_TRIGGERED, ALICE_USER, APPROVE_REASON,
        SOME_ACTION_CLOCK));
      var approved = pending.toBuilder().orders(List.of(APPROVAL)).statusHistory(history).build();
      assertThat(actual).isEqualTo(new WriteOffChangeResult(approved, new WriteOffPostingRequested(
        pending.publicId(), SOME_EXCHANGE_ID, null, firstReference(pending), WRITE_OFF_REASON, ENTRIES)));
    }

    @Test
    void shouldRequestThePostingOfADepositNoExchangeHoldsUnderItsAddress() {
      // given
      var pending = pendingWriteOffOfADepositNoExchangeHolds();

      // when
      var actual = pending.ordered(APPROVAL, SOME_ACTION_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new WriteOffPostingRequested(pending.publicId(), null, WRITE_OFF_DEPOSIT_ADDRESS,
        firstReference(pending), WRITE_OFF_REASON, ENTRIES));
    }

    @Test
    void shouldPublishNothingWhenRejected() {
      // given
      var pending = pendingWriteOff();

      // when
      var actual = pending.ordered(REJECTION, SOME_ACTION_CLOCK);

      // then
      var history = new ArrayList<>(pending.statusHistory());
      history.add(StatusHistory.newStatus(WriteOff.Status.REJECTED, BOB_USER, REJECT_REASON, SOME_ACTION_CLOCK));
      assertThat(actual).isEqualTo(new WriteOffChangeResult(
        pending.toBuilder().orders(List.of(REJECTION)).statusHistory(history).build(), null));
    }

    @Test
    void shouldRequestTheSameEntriesUnderTheNextNumberWhenRetried() {
      // given
      var refused = refusedWriteOff();

      // when
      var actual = refused.ordered(RETRY, SOME_ACTION_CLOCK);

      // then
      var history = new ArrayList<>(refused.statusHistory());
      history.add(StatusHistory.newStatus(WriteOff.Status.POSTING_TRIGGERED, ALICE_USER, RETRY_REASON,
        SOME_ACTION_CLOCK));
      var retried = refused.toBuilder().orders(List.of(APPROVAL, RETRY)).statusHistory(history).build();
      assertThat(actual).isEqualTo(new WriteOffChangeResult(retried, new WriteOffPostingRequested(
        refused.publicId(), SOME_EXCHANGE_ID, null, retriedReference(refused, 2), WRITE_OFF_REASON, ENTRIES)));
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffTest#ordersNotOffered")
    void shouldRefuseAnOrderItsStatusDoesNotOffer(WriteOff writeOff, WriteOffOrder order) {
      // when / then
      assertThatThrownBy(() -> writeOff.ordered(order, SOME_ACTION_CLOCK))
        .isInstanceOf(WriteOffActionNotOfferedException.class)
        .hasMessage("Write-off %s offers no %s in status %s".formatted(writeOff.publicId(), order.action(),
          writeOff.getCurrentState()));
    }

    @Test
    void shouldTakeAnOrderWithANewKeyAsNew() {
      // when
      var actual = approvedWriteOff().isReplayOf(REJECTION);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldTakeTheSameOrderUnderItsKeyAsAReplay() {
      // when
      var actual = postedWriteOff().isReplayOf(APPROVAL);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldTakeTheSameOrderUnderItsKeyInAnotherCaseAsAReplay() {
      // given
      var shouted = new WriteOffOrder(APPROVE_KEY.toUpperCase(java.util.Locale.ROOT), WriteOffAction.APPROVE,
        APPROVE_REASON, ALICE_USER);

      // when
      var actual = postedWriteOff().isReplayOf(shouted);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldRefuseAKeyReusedForAnotherAction() {
      // given
      var reused = new WriteOffOrder(APPROVE_KEY, WriteOffAction.REJECT, APPROVE_REASON, ALICE_USER);

      // when / then
      assertThatThrownBy(() -> approvedWriteOff().isReplayOf(reused))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different write-off order".formatted(APPROVE_KEY));
    }

    @Test
    void shouldRefuseAKeyReusedWithAnotherReason() {
      // given
      var reused = new WriteOffOrder(APPROVE_KEY, WriteOffAction.APPROVE, "Another reason", ALICE_USER);

      // when / then
      assertThatThrownBy(() -> approvedWriteOff().isReplayOf(reused))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different write-off order".formatted(APPROVE_KEY));
    }
  }

  static Stream<Arguments> ordersNotOffered() {
    return Stream.of(
      Arguments.of(approvedWriteOff(), APPROVAL), Arguments.of(postedWriteOff(), APPROVAL),
      Arguments.of(refusedWriteOff(), APPROVAL), Arguments.of(rejectedWriteOff(), APPROVAL),
      Arguments.of(approvedWriteOff(), REJECTION), Arguments.of(postedWriteOff(), REJECTION),
      Arguments.of(refusedWriteOff(), REJECTION), Arguments.of(rejectedWriteOff(), REJECTION),
      Arguments.of(pendingWriteOff(), RETRY), Arguments.of(approvedWriteOff(), RETRY),
      Arguments.of(postedWriteOff(), RETRY), Arguments.of(rejectedWriteOff(), RETRY));
  }

  @Nested
  class Results {

    @Test
    void shouldCompleteWhenPosted() {
      // given
      var approved = approvedWriteOff();

      // when
      var actual = approved.posted(PostingOutcome.POSTED, SOME_DROP_CLOCK);

      // then
      var history = new ArrayList<>(approved.statusHistory());
      history.add(StatusHistory.newStatus(WriteOff.Status.POSTING_COMPLETED, UserDetails.SYSTEM_USER, null,
        SOME_DROP_CLOCK));
      assertThat(actual).isEqualTo(new WriteOffChangeResult(approved.toBuilder().statusHistory(history).build(),
        null));
    }

    @Test
    void shouldFailWhenRefused() {
      // given
      var approved = approvedWriteOff();

      // when
      var actual = approved.posted(PostingOutcome.REFUSED, SOME_DROP_CLOCK);

      // then
      var history = new ArrayList<>(approved.statusHistory());
      history.add(StatusHistory.newStatus(WriteOff.Status.POSTING_FAILED, UserDetails.SYSTEM_USER,
        "ledger-service refused the Posting", SOME_DROP_CLOCK));
      assertThat(actual).isEqualTo(new WriteOffChangeResult(approved.toBuilder().statusHistory(history).build(),
        null));
    }

    @Test
    void shouldMatchItsSubjectExactly() {
      // given
      var writeOff = pendingWriteOff();

      // when
      var actual = List.of(writeOff.hasSubject(SOME_EXCHANGE_ID, null), writeOff.hasSubject(UUID.randomUUID(), null),
        writeOff.hasSubject(SOME_EXCHANGE_ID, WRITE_OFF_DEPOSIT_ADDRESS), writeOff.hasSubject(null, null));

      // then
      assertThat(actual).containsExactly(true, false, false, false);
    }
  }

  @Nested
  class Shortfalls {

    private static final String SHORTFALL_ORIGIN = SOME_EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";

    @ParameterizedTest
    @ValueSource(strings = {"", ":2"})
    void shouldTellTheExchangeItsShortfallIsPosted(String number) {
      // given
      var approved = approvedWriteOff(pendingShortfallWriteOff(SHORTFALL_ORIGIN + number));

      // when
      var actual = approved.posted(PostingOutcome.POSTED, SOME_DROP_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new ShortfallWriteOffSettled(approved.publicId(), SOME_EXCHANGE_ID,
        SHORTFALL_ORIGIN + number, true));
    }

    @Test
    void shouldTellTheExchangeItsShortfallIsRejected() {
      // given
      var pending = pendingShortfallWriteOff(SHORTFALL_ORIGIN);

      // when
      var actual = pending.ordered(REJECTION, SOME_ACTION_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new ShortfallWriteOffSettled(pending.publicId(), SOME_EXCHANGE_ID,
        SHORTFALL_ORIGIN, false));
    }

    @Test
    void shouldTellTheExchangeNothingWhenItsShortfallsPostingIsRefused() {
      // given
      var approved = approvedWriteOff(pendingShortfallWriteOff(SHORTFALL_ORIGIN));

      // when
      var actual = approved.posted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).event();

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldTellTheExchangeItsShortfallIsPostedOnceARefusedPostingIsRetried() {
      // given
      var refused = approvedWriteOff(pendingShortfallWriteOff(SHORTFALL_ORIGIN))
        .posted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).writeOff();
      var retried = refused.ordered(RETRY, SOME_ACTION_CLOCK).writeOff();

      // when
      var actual = retried.posted(PostingOutcome.POSTED, SOME_DROP_CLOCK).event();

      // then
      assertThat(actual).isEqualTo(new ShortfallWriteOffSettled(retried.publicId(), SOME_EXCHANGE_ID,
        SHORTFALL_ORIGIN, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"X0123456789:DROPPED", "VENUE_RETURN_SHORTFALL:0", "VENUE_RETURN_SHORTFALLS"})
    void shouldTakeOnlyAShortfallsOriginAsOne(String suffix) {
      // when
      var actual = pendingShortfallWriteOff(SOME_EXCHANGE_ID + ":" + suffix).settlesAShortfall();

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class Transitions {

    private static final Set<StateMachine.Transition<WriteOff.Status>> LISTED = Set.of(
      transition(WriteOff.Status.PENDING, WriteOff.Status.POSTING_TRIGGERED),
      transition(WriteOff.Status.PENDING, WriteOff.Status.REJECTED),
      transition(WriteOff.Status.POSTING_TRIGGERED, WriteOff.Status.POSTING_COMPLETED),
      transition(WriteOff.Status.POSTING_TRIGGERED, WriteOff.Status.POSTING_FAILED),
      transition(WriteOff.Status.POSTING_FAILED, WriteOff.Status.POSTING_TRIGGERED));

    private static StateMachine.Transition<WriteOff.Status> transition(WriteOff.Status from, WriteOff.Status to) {
      return new StateMachine.Transition<>(from, to);
    }

    @Test
    void shouldListExactlyTheAllowedStatusChanges() {
      // when
      var actual = WriteOff.STATE_MACHINE.transitions();

      // then
      assertThat(actual).isEqualTo(LISTED);
    }

    @Test
    void shouldRefuseEveryStatusChangeNotListed() {
      // given
      var notListed = new ArrayList<StateMachine.Transition<WriteOff.Status>>();
      for (var from : WriteOff.Status.values()) {
        for (var to : WriteOff.Status.values()) {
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
    void shouldNameTheWriteOffAndBothStatusesWhenRefusing() {
      // given
      var pending = pendingWriteOff();

      // when / then
      assertThatThrownBy(() -> pending.posted(PostingOutcome.POSTED, SOME_DROP_CLOCK))
        .isInstanceOf(WriteOffStateMachineException.class)
        .hasMessage("Write-off %s cannot move from PENDING to POSTING_COMPLETED".formatted(pending.publicId()));
    }

    private static WriteOff inStatus(WriteOff.Status status) {
      var writeOff = pendingWriteOff();
      var history = new ArrayList<>(writeOff.statusHistory());
      history.add(StatusHistory.newStatus(status, UserDetails.SYSTEM_USER, null, SOME_DEPOSIT_CLOCK));
      return writeOff.toBuilder().statusHistory(history).build();
    }

    private static boolean refuses(WriteOff writeOff, WriteOff.Status to) {
      try {
        WriteOff.STATE_MACHINE.getTransitionAction(writeOff, to);
        return false;
      } catch (WriteOffStateMachineException e) {
        return true;
      }
    }
  }
}
