package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.OTHER_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.PostingRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.PostingRetryOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositCommandHandlerTest {

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private OperatorActionRepository actions;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private UnassignedDepositCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositCommandHandler(deposits, actions, publisher, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldReturnTheLockedDepositPublishTheRequestAndRecordTheAction() {
    // given
    var deposit = depositPostingCompleted();
    var change = deposit.returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK);
    given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));
    given(deposits.save(change.unassignedDeposit())).willReturn(change.unassignedDeposit());
    var action = OperatorAction.record(ALICE_USER, OperatorActionType.RETURN_UNASSIGNED_DEPOSIT,
      new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString()), SOME_REASON,
      SOME_ACTION_CLOCK);

    // when
    var actual = handler.requestReturn(deposit.publicId(), SOME_RETURN_ORDER, FEE_ESTIMATE);

    // then
    assertThat(actual).isEqualTo(change.unassignedDeposit());
    then(publisher).should().publish(Objects.requireNonNull(change.event()));
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
  }

  @Test
  void shouldAnswerAReplayFoundUnderTheLock() {
    // given
    var deposit = returnTriggered();
    given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));

    // when
    var actual = handler.requestReturn(deposit.publicId(), SOME_RETURN_ORDER, FEE_ESTIMATE);

    // then
    assertThat(actual).isEqualTo(deposit);
    then(deposits).shouldHaveNoMoreInteractions();
    then(actions).shouldHaveNoInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseASecondReturnThatLostTheLock() {
    // given
    var deposit = returnTriggered();
    given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));
    var other = new ReturnOrder("7d2a9e3c-0f5b-4a4d-9e8c-3b2f4a5e6d7c", "bc1qother", SOME_REASON, ALICE_USER);

    // when / then
    assertThatThrownBy(() -> handler.requestReturn(deposit.publicId(), other, FEE_ESTIMATE))
      .isInstanceOf(DepositNotReturnableException.class)
      .hasMessage("Unassigned deposit %s cannot be returned in status RETURN_TRIGGERED".formatted(deposit.publicId()));
    then(actions).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseADepositNoOneHas() {
    // given
    var publicId = UUID.randomUUID();
    given(deposits.getAndLock(publicId)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.requestReturn(publicId, SOME_RETURN_ORDER, FEE_ESTIMATE))
      .isInstanceOf(UnassignedDepositNotFoundException.class);
  }

  @Nested
  class PostingRetryTests {

    @Test
    void shouldRetryTheLockedDepositPublishTheRequestAndRecordTheKeyedAction() {
      // given
      var deposit = depositPostingFailed();
      var change = deposit.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));
      given(deposits.save(change.unassignedDeposit())).willReturn(change.unassignedDeposit());
      var action = OperatorAction.keyed(ALICE_USER, OperatorActionType.RETRY_UNASSIGNED_POSTING,
        new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString()), RETRY_REASON,
        SOME_RETRY_KEY, SOME_ACTION_CLOCK);

      // when
      handler.retryPosting(deposit.publicId(), SOME_POSTING_RETRY_ORDER);

      // then
      then(publisher).should().publish(Objects.requireNonNull(change.event()));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldAnswerTheSavedDeposit() {
      // given
      var deposit = returnPostingFailed();
      var change = deposit.postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK);
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));
      given(deposits.save(change.unassignedDeposit())).willReturn(change.unassignedDeposit());

      // when
      var actual = handler.retryPosting(deposit.publicId(), SOME_POSTING_RETRY_ORDER);

      // then
      assertThat(actual).isEqualTo(change.unassignedDeposit());
    }

    @Test
    void shouldWriteNothingForARetryReplayedUnderTheLock() {
      // given
      var deposit = depositPostingRetried();
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));

      // when
      handler.retryPosting(deposit.publicId(), SOME_POSTING_RETRY_ORDER);

      // then
      then(deposits).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerAReplayWithTheDepositAsItStands() {
      // given
      var deposit = depositPostingRetried();
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));

      // when
      var actual = handler.retryPosting(deposit.publicId(), SOME_POSTING_RETRY_ORDER);

      // then
      assertThat(actual).isEqualTo(deposit);
    }

    @Test
    void shouldWriteNothingForARetryReplayedAfterItsPostingWasRecorded() {
      // given
      var deposit = depositPostingRetried().depositPosted(PostingOutcome.POSTED, SOME_ACTION_CLOCK)
        .unassignedDeposit();
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));

      // when
      handler.retryPosting(deposit.publicId(), SOME_POSTING_RETRY_ORDER);

      // then
      then(deposits).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAKeyReusedWithAnotherReason() {
      // given
      var deposit = depositPostingRetried();
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));
      var order = new PostingRetryOrder(SOME_RETRY_KEY, "Another reason", ALICE_USER);

      // when / then
      assertThatThrownBy(() -> handler.retryPosting(deposit.publicId(), order))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different Posting retry".formatted(SOME_RETRY_KEY));
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseASecondRetryThatLostTheLock() {
      // given
      var deposit = depositPostingRetried();
      given(deposits.getAndLock(deposit.publicId())).willReturn(Optional.of(deposit));

      // when / then
      assertThatThrownBy(() -> handler.retryPosting(deposit.publicId(), OTHER_POSTING_RETRY_ORDER))
        .isInstanceOf(PostingRetryNotOfferedException.class)
        .hasMessage("Unassigned deposit %s offers no Posting retry in status DEPOSIT_POSTING_TRIGGERED"
          .formatted(deposit.publicId()));
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseADepositNoOneHas() {
      // given
      var publicId = UUID.randomUUID();
      given(deposits.getAndLock(publicId)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.retryPosting(publicId, SOME_POSTING_RETRY_ORDER))
        .isInstanceOf(UnassignedDepositNotFoundException.class);
    }
  }
}
