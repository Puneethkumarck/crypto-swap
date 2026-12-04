package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositNotified;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositNotifiedHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private UnassignedDepositNotifiedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositNotifiedHandler(deposits, new UnassignedDepositStateUpdater(), publisher,
      REQUIRED_CONFIRMATIONS, SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldKeepADepositFirstSeenBelowItsConfirmations() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());

    // when
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(1)));

    // then
    then(deposits).should().save(argThatIsEqualIgnoringTimestampsAnd(confirmingDeposit(), "id", "publicId"));
    then(publisher).should().publish(null);
  }

  @Test
  void shouldConfirmAndRequestThePostingOfADepositFirstSeenWithItsConfirmations() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var expected = depositPostingTriggered(UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(2),
      2, SOME_DEPOSIT_CLOCK).unassignedDeposit());

    // when
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(2)));

    // then
    then(deposits).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
    then(publisher).should().publish(argThatIsEqualIgnoringTimestampsAnd(postingRequested(UUID.randomUUID()),
      "publicId"));
  }

  @Test
  void shouldRaiseTheConfirmationsOfAKeptDeposit() {
    // given
    var deposit = UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(0), 2, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(1)));

    // then
    then(deposits).should().save(deposit.confirmationsRose(1).unassignedDeposit());
    then(publisher).should().publish(null);
  }

  @Test
  void shouldConfirmAKeptDepositAndRequestItsPosting() {
    // given
    var deposit = confirmingDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(2)));

    // then
    then(deposits).should().save(depositPostingTriggered(deposit));
    then(publisher).should().publish(postingRequested(deposit.publicId()));
  }

  @Test
  void shouldChangeNothingForADroppedOrConfirmedDeposit() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(droppedDeposit()), Optional.of(depositPostingTriggered()));

    // when
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(2)));
    handler.handle(new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(3)));

    // then
    then(deposits).should(org.mockito.Mockito.times(2)).findByKey(KEY);
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetTheLoserOfTwoFirstNotificationsBeTriedAgain() {
    // given
    var lost = ConcurrentChangeException.ofUnassignedDeposit(KEY, new IllegalStateException("duplicate"));
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(confirmingDeposit(), "id", "publicId"))).willThrow(lost);
    var notified = new UnassignedDepositNotified(UNASSIGNED_ADDRESS, unassignedSeenDeposit(1));

    // when / then
    assertThatThrownBy(() -> handler.handle(notified)).isSameAs(lost);
  }

  private static UnassignedDepositPostingRequested postingRequested(UUID publicId) {
    return new UnassignedDepositPostingRequested(publicId, UNASSIGNED_ADDRESS, KEY + ":DEPOSIT_POSTING_TRIGGERED",
      UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.CREDIT, DEPOSIT_AMOUNT)));
  }
}
