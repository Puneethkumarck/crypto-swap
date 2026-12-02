package com.cryptoswap.venue.domain.withdrawal;

import static com.cryptoswap.venue.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.FEE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_FAILURE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_REFUSAL;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.WITHDRAW_ETH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.aRequestWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.attemptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.newWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalNotFoundException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRaceException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalClaim;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalLimits;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WithdrawalCommandHandlerTest {

  private static final int MAX_FAILED_CHECKS = 2;

  @Mock
  private WithdrawalRepository repository;

  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private WithdrawalCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new WithdrawalCommandHandler(repository, publisher, new WithdrawalClaim(CLAIM),
      new WithdrawalLimits(MAX_FAILED_CHECKS, 10), CLAIM_ENDED_CLOCK);
  }

  @Nested
  class WhenRecording {

    @Test
    void shouldRecordAndClaimANewRequest() {
      // given
      var expected = Withdrawal.createNew(WITHDRAW_ETH, CLAIM_ENDED_CLOCK, CLAIM);
      given(repository.findByReference(WITHDRAW_ETH.idempotencyReference())).willReturn(Optional.empty());
      given(repository.save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"))).willReturn(expected);

      // when
      var recorded = handler.record(WITHDRAW_ETH);

      // then
      assertThat(recorded).isSameAs(expected);
    }

    @Test
    void shouldReturnAnAcceptedWithdrawalAsItIs() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findByReference(WITHDRAW_ETH.idempotencyReference())).willReturn(Optional.of(accepted));

      // when
      var recorded = handler.record(WITHDRAW_ETH);

      // then
      assertThat(recorded).isSameAs(accepted);
    }

    @Test
    void shouldClaimAWithdrawalBeingSentWhoseClaimEnded() {
      // given
      var withdrawal = attemptedWithdrawal();
      var claimed = withdrawal.claim(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();
      given(repository.findByReference(WITHDRAW_ETH.idempotencyReference())).willReturn(Optional.of(withdrawal));
      given(repository.save(claimed)).willReturn(claimed);

      // when
      var recorded = handler.record(WITHDRAW_ETH);

      // then
      assertThat(recorded).isEqualTo(claimed);
    }

    @Test
    void shouldRefuseAWithdrawalAnotherDeliveryHolds() {
      // given
      var held = newWithdrawal().claim(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();
      given(repository.findByReference(WITHDRAW_ETH.idempotencyReference())).willReturn(Optional.of(held));

      // when / then
      assertThatThrownBy(() -> handler.record(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalRaceException.class)
        .hasMessage("Withdrawal %s is claimed by another delivery".formatted(held.idempotencyReference()));
    }

    @Test
    void shouldRefuseAReferenceReusedForAnotherWithdrawal() {
      // given
      var other = aRequestWithdrawal().address("0xanother").build();
      given(repository.findByReference(other.idempotencyReference())).willReturn(Optional.of(newWithdrawal()));

      // when / then
      assertThatThrownBy(() -> handler.record(other))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("Reference %s already names another withdrawal".formatted(other.idempotencyReference()));
      then(publisher).shouldHaveNoInteractions();
    }
  }

  @Test
  void shouldCommitTheAttemptWithAFreshClaim() {
    // given
    var withdrawal = newWithdrawal();
    var attempted = withdrawal.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();
    given(repository.save(attempted)).willReturn(attempted);

    // when
    var saved = handler.recordSendAttempt(withdrawal);

    // then
    assertThat(saved).isEqualTo(attempted);
  }

  @Nested
  class WhenTheVenueAnswersTheSend {

    @Test
    void shouldAcceptItAndPublishNothing() {
      // given
      var held = attemptedWithdrawal();
      var expected = held.accept(VENUE_WITHDRAWAL_REFERENCE, CLAIM_ENDED_CLOCK);
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));
      given(repository.save(expected.withdrawal())).willReturn(expected.withdrawal());

      // when
      handler.accept(held, VENUE_WITHDRAWAL_REFERENCE);

      // then
      then(repository).should().save(expected.withdrawal());
      then(publisher).should().publish(null);
    }

    @Test
    void shouldFailARefusedSendAndPublishTheResult() {
      // given
      var held = attemptedWithdrawal();
      var expected = held.failSend(SOME_REFUSAL, CLAIM_ENDED_CLOCK);
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));
      given(repository.save(expected.withdrawal())).willReturn(expected.withdrawal());

      // when
      handler.failSend(held, SOME_REFUSAL);

      // then
      then(publisher).should().publish(expected.event());
    }

    @Test
    void shouldChangeNothingWhenAnotherDeliveryRecordedTheAnswerFirst() {
      // given
      var held = attemptedWithdrawal();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(acceptedWithdrawal()));

      // when
      handler.failSend(held, SOME_REFUSAL);

      // then
      then(repository).should().findByPublicId(held.publicId());
      then(repository).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAWithdrawalThatIsNotRecorded() {
      // given
      var held = attemptedWithdrawal();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.accept(held, VENUE_WITHDRAWAL_REFERENCE))
        .isInstanceOf(WithdrawalNotFoundException.class)
        .hasMessage("No withdrawal %s is recorded".formatted(held.publicId()));
    }
  }

  @Nested
  class WhenGivingUpTheClaim {

    @Test
    void shouldGiveUpTheClaimThisDeliveryHolds() {
      // given
      var held = attemptedWithdrawal();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));

      // when
      handler.unclaim(held, false);

      // then
      then(repository).should().save(held.unclaim().withdrawal());
    }

    @Test
    void shouldForgetTheAttemptWhenTheVenueDidNotTakeTheFirstSend() {
      // given
      var held = attemptedWithdrawal();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));

      // when
      handler.unclaim(held, true);

      // then
      then(repository).should().save(held.unclaim().withdrawal().forgetSendAttempt().withdrawal());
    }

    @Test
    void shouldLeaveAClaimAnotherDeliveryTookSince() {
      // given
      var held = newWithdrawal();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(
        held.claim(CLAIM_ENDED_CLOCK, CLAIM).withdrawal()));

      // when
      handler.unclaim(held, false);

      // then
      then(repository).should().findByPublicId(held.publicId());
      then(repository).shouldHaveNoMoreInteractions();
    }
  }

  @Nested
  class WhenConfirming {

    @Test
    void shouldCompleteItAndPublishTheResult() {
      // given
      var accepted = acceptedWithdrawal();
      var expected = accepted.complete(TRANSACTION_HASH, FEE, CLAIM_ENDED_CLOCK);
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(repository.save(expected.withdrawal())).willReturn(expected.withdrawal());

      // when
      handler.complete(accepted.id(), TRANSACTION_HASH, FEE);

      // then
      then(publisher).should().publish(expected.event());
    }

    @Test
    void shouldFailItAndPublishTheResult() {
      // given
      var accepted = acceptedWithdrawal();
      var expected = accepted.failConfirmation(SOME_FAILURE, CLAIM_ENDED_CLOCK);
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(repository.save(expected.withdrawal())).willReturn(expected.withdrawal());

      // when
      handler.failConfirmation(accepted.id(), SOME_FAILURE);

      // then
      then(publisher).should().publish(expected.event());
    }

    @Test
    void shouldChangeNothingOnceItSettled() {
      // given
      var settled = acceptedWithdrawal().complete(TRANSACTION_HASH, FEE, CLAIM_ENDED_CLOCK).withdrawal();
      given(repository.findById(settled.id())).willReturn(Optional.of(settled));

      // when
      handler.failConfirmation(settled.id(), SOME_FAILURE);

      // then
      then(repository).should().findById(settled.id());
      then(repository).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldCountAFailedCheck() {
      // given
      var accepted = acceptedWithdrawal();
      var counted = accepted.recordFailedCheck(MAX_FAILED_CHECKS, "no hash", CLAIM_ENDED_CLOCK).withdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(repository.save(counted)).willReturn(counted);

      // when
      handler.recordFailedCheck(accepted.id(), "no hash");

      // then
      then(repository).should().save(counted);
    }

    @Test
    void shouldParkItAtTheLimit() {
      // given
      var once = acceptedWithdrawal().recordFailedCheck(MAX_FAILED_CHECKS, "no hash", CLAIM_ENDED_CLOCK)
        .withdrawal();
      var parked = once.recordFailedCheck(MAX_FAILED_CHECKS, "no hash", CLAIM_ENDED_CLOCK).withdrawal();
      given(repository.findById(once.id())).willReturn(Optional.of(once));
      given(repository.save(parked)).willReturn(parked);

      // when
      handler.recordFailedCheck(once.id(), "no hash");

      // then
      then(repository).should().save(parked);
      then(publisher).should().publish(null);
    }

    @Test
    void shouldCountNothingForAWithdrawalNoLongerAwaitingConfirmation() {
      // given
      var withdrawal = newWithdrawal();
      given(repository.findById(withdrawal.id())).willReturn(Optional.of(withdrawal));

      // when
      handler.recordFailedCheck(withdrawal.id(), "no hash");

      // then
      then(repository).should().findById(withdrawal.id());
      then(repository).shouldHaveNoMoreInteractions();
    }
  }
}
