package com.cryptoswap.venue.domain.withdrawal;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_REFUSAL;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TOO_LATE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.WITHDRAW_ETH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.attemptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.newWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.venue.domain.exceptions.SendNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalUnsettledException;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WithdrawalServiceTest {

  private static final IllegalStateException DOWN = new IllegalStateException("down");

  @Mock
  private WithdrawalCommandHandler commandHandler;

  @Mock
  private VenueWithdrawals venue;

  private WithdrawalService service(Clock clock) {
    return new WithdrawalService(commandHandler, venue, clock);
  }

  private Withdrawal recorded(Withdrawal withdrawal) {
    given(commandHandler.record(WITHDRAW_ETH)).willReturn(withdrawal);
    return withdrawal;
  }

  private Withdrawal givenAttemptRecorded(Withdrawal withdrawal) {
    var attempted = withdrawal.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();
    given(commandHandler.recordSendAttempt(withdrawal)).willReturn(attempted);
    return attempted;
  }

  @Test
  void shouldDoNothingForAWithdrawalTheVenueAccepted() {
    // given
    recorded(acceptedWithdrawal());

    // when
    service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH);

    // then
    then(commandHandler).should().record(WITHDRAW_ETH);
    then(commandHandler).shouldHaveNoMoreInteractions();
    then(venue).shouldHaveNoInteractions();
  }

  @Nested
  class WhenNoSendWasAttempted {

    @Test
    void shouldRecordTheAttemptThenSendAndAcceptIt() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Accepted(VENUE_WITHDRAWAL_REFERENCE));

      // when
      service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH);

      // then
      var inOrder = inOrder(commandHandler, venue);
      then(commandHandler).should(inOrder).recordSendAttempt(withdrawal);
      then(venue).should(inOrder).send(withdrawal.order());
      then(commandHandler).should(inOrder).accept(attempted, VENUE_WITHDRAWAL_REFERENCE);
      then(venue).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldFailItWhenTheVenueRefusesTheFirstSend() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Refused(SOME_REFUSAL));

      // when
      service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH);

      // then
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).should().recordSendAttempt(withdrawal);
      then(commandHandler).should().failSend(attempted, SOME_REFUSAL);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldForgetTheAttemptWhenTheVenueDoesNotTakeIt() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      var failure = SendNotTakenException.of(withdrawal.publicId().toString(), DOWN);
      given(venue.send(withdrawal.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH)).isSameAs(failure);
      then(commandHandler).should().unclaim(attempted, true);
    }

    @Test
    void shouldKeepTheClaimAndTheAttemptWhenTheOutcomeIsUnknown() {
      // given
      var withdrawal = recorded(newWithdrawal());
      givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willThrow(VenueServerException.noAnswer("Binance", DOWN));

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalUnsettledException.class)
        .hasMessage("The Venue has not settled withdrawal %s: Binance did not answer".formatted(withdrawal.publicId()));
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).should().recordSendAttempt(withdrawal);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldKeepTheClaimWhenTheVenueRefusesWithAnUnknownOutcome() {
      // given
      var withdrawal = recorded(newWithdrawal());
      givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willThrow(VenueRefusedException.refused("Binance", 408, DOWN));

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalUnsettledException.class);
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).should().recordSendAttempt(withdrawal);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldKeepTheClaimWhenTheAcceptedSendCannotBeRecorded() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Accepted(VENUE_WITHDRAWAL_REFERENCE));
      var lost = new IllegalStateException("database lost");
      willThrow(lost).given(commandHandler).accept(attempted, VENUE_WITHDRAWAL_REFERENCE);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH)).isSameAs(lost);
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).should().recordSendAttempt(withdrawal);
      then(commandHandler).should().accept(attempted, VENUE_WITHDRAWAL_REFERENCE);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldForgetTheAttemptWhenARefusedFirstSendCannotBeRecorded() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Refused(SOME_REFUSAL));
      var lost = new IllegalStateException("database lost");
      willThrow(lost).given(commandHandler).failSend(attempted, SOME_REFUSAL);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH)).isSameAs(lost);
      then(commandHandler).should().unclaim(attempted, true);
    }

    @Test
    void shouldGiveUpItsClaimWhenTheAttemptCannotBeRecorded() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var lost = new IllegalStateException("database lost");
      given(commandHandler.recordSendAttempt(withdrawal)).willThrow(lost);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH)).isSameAs(lost);
      then(commandHandler).should().unclaim(withdrawal, false);
      then(venue).shouldHaveNoInteractions();
    }

    @Test
    void shouldKeepTheFailureWhenTheClaimCannotBeGivenUp() {
      // given
      var withdrawal = recorded(newWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      var failure = SendNotTakenException.of(withdrawal.publicId().toString(), DOWN);
      given(venue.send(withdrawal.order())).willThrow(failure);
      var lost = new IllegalStateException("database lost");
      willThrow(lost).given(commandHandler).unclaim(attempted, true);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH))
        .isSameAs(failure)
        .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(lost));
    }
  }

  @Nested
  class WhenAnEarlierDeliveryAttemptedTheSend {

    @Test
    void shouldAcceptTheWithdrawalTheVenueListsWithoutSendingAgain() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      given(venue.find(withdrawal.order(), REQUESTED_AT)).willReturn(Optional.of(VENUE_WITHDRAWAL_REFERENCE));

      // when
      service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH);

      // then
      then(venue).should().find(withdrawal.order(), REQUESTED_AT);
      then(venue).shouldHaveNoMoreInteractions();
      then(commandHandler).should().accept(withdrawal, VENUE_WITHDRAWAL_REFERENCE);
    }

    @Test
    void shouldSendAgainWhenTheVenueListsNone() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.find(withdrawal.order(), REQUESTED_AT)).willReturn(Optional.empty());
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Accepted(VENUE_WITHDRAWAL_REFERENCE));

      // when
      service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH);

      // then
      var inOrder = inOrder(venue, commandHandler);
      then(venue).should(inOrder).find(withdrawal.order(), REQUESTED_AT);
      then(venue).should(inOrder).send(withdrawal.order());
      then(commandHandler).should(inOrder).accept(attempted, VENUE_WITHDRAWAL_REFERENCE);
    }

    @Test
    void shouldNeverSendAgainOnceTheFirstAttemptIsTooOld() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      given(venue.find(withdrawal.order(), REQUESTED_AT)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> service(TOO_LATE_CLOCK).handle(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalUnsettledException.class)
        .hasMessage("The Venue has not settled withdrawal %s: %s".formatted(withdrawal.publicId(),
          WithdrawalService.TOO_LATE_TO_RESEND));
      then(venue).shouldHaveNoMoreInteractions();
      then(commandHandler).should().unclaim(withdrawal, false);
    }

    @Test
    void shouldSendNothingWhenTheLookUpFails() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      given(venue.find(withdrawal.order(), REQUESTED_AT))
        .willThrow(VenueUnavailableException.unexpectedAnswer("two withdrawals"));

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalUnsettledException.class)
        .hasMessage("The Venue has not settled withdrawal %s: two withdrawals".formatted(withdrawal.publicId()));
      then(venue).shouldHaveNoMoreInteractions();
      then(commandHandler).should().unclaim(withdrawal, false);
    }

    @Test
    void shouldKeepItInFlightWhenTheVenueRefusesTheResend() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      givenAttemptRecorded(withdrawal);
      given(venue.find(withdrawal.order(), REQUESTED_AT)).willReturn(Optional.empty());
      given(venue.send(withdrawal.order())).willReturn(new VenueWithdrawalSend.Refused(SOME_REFUSAL));

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH))
        .isInstanceOf(WithdrawalUnsettledException.class)
        .hasMessage("The Venue has not settled withdrawal %s: %s".formatted(withdrawal.publicId(),
          WithdrawalService.RESEND_REFUSED.formatted(SOME_REFUSAL)));
      then(commandHandler).should().record(WITHDRAW_ETH);
      then(commandHandler).should().recordSendAttempt(withdrawal);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldKeepTheAttemptWhenTheVenueDoesNotTakeTheResend() {
      // given
      var withdrawal = recorded(attemptedWithdrawal());
      var attempted = givenAttemptRecorded(withdrawal);
      given(venue.find(withdrawal.order(), REQUESTED_AT)).willReturn(Optional.empty());
      var failure = SendNotTakenException.of(withdrawal.publicId().toString(), DOWN);
      given(venue.send(withdrawal.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service(CLAIM_ENDED_CLOCK).handle(WITHDRAW_ETH)).isSameAs(failure);
      then(commandHandler).should().unclaim(attempted, false);
    }
  }
}
