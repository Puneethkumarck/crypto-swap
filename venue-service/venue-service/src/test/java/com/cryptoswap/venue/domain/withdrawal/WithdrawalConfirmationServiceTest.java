package com.cryptoswap.venue.domain.withdrawal;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.FEE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_FAILURE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.completedWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService.CheckOutcome;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalLimits;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WithdrawalConfirmationServiceTest {

  private static final int PER_POLL = 2;
  private static final IllegalStateException DOWN = new IllegalStateException("down");

  @Mock
  private WithdrawalRepository repository;

  @Mock
  private VenueWithdrawals venue;

  @Mock
  private WithdrawalCommandHandler commandHandler;

  private WithdrawalConfirmationService service;

  @BeforeEach
  void setUp() {
    service = new WithdrawalConfirmationService(repository, venue, commandHandler, new WithdrawalLimits(5, PER_POLL));
  }

  @Nested
  class WhenChecking {

    @Test
    void shouldCompleteAWithdrawalTheVenueReportsCompleted() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT))
        .willReturn(new VenueWithdrawalStatus.Completed(TRANSACTION_HASH, FEE));

      // when
      var outcome = service.check(accepted.id());

      // then
      assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
      then(commandHandler).should().complete(accepted.id(), TRANSACTION_HASH, FEE);
    }

    @Test
    void shouldFailAWithdrawalTheVenueReportsFailed() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willReturn(new VenueWithdrawalStatus.Failed(SOME_FAILURE));

      // when
      service.check(accepted.id());

      // then
      then(commandHandler).should().failConfirmation(accepted.id(), SOME_FAILURE);
    }

    @Test
    void shouldCountAnUnusableAnswerAgainstTheWithdrawal() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willReturn(new VenueWithdrawalStatus.Unusable("no hash"));

      // when
      service.check(accepted.id());

      // then
      then(commandHandler).should().recordFailedCheck(accepted.id(), "no hash");
    }

    @Test
    void shouldCountNothingWhileItIsPending() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willReturn(new VenueWithdrawalStatus.Pending());

      // when
      var outcome = service.check(accepted.id());

      // then
      assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldReportTheVenueDownWhenItIsUnavailable() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willThrow(VenueServerException.noAnswer("Binance", DOWN));

      // when
      var outcome = service.check(accepted.id());

      // then
      assertThat(outcome).isEqualTo(CheckOutcome.VENUE_DOWN);
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldReportTheVenueDownWhenItRefusesOurConfiguration() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT))
        .willThrow(VenueRefusedException.refused("Binance", 401, DOWN));

      // when
      var outcome = service.check(accepted.id());

      // then
      assertThat(outcome).isEqualTo(CheckOutcome.VENUE_DOWN);
    }

    @Test
    void shouldSkipAWithdrawalThatNoLongerAwaitsConfirmation() {
      // given
      var completed = completedWithdrawal();
      given(repository.findById(completed.id())).willReturn(Optional.of(completed));

      // when
      var outcome = service.check(completed.id());

      // then
      assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
      then(venue).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenPaging {

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @Test
    void shouldStartFromTheOldest() {
      // given
      given(repository.findAwaitingConfirmationAfter(null, PER_POLL)).willReturn(List.of(first, second));

      // when
      var page = service.openWithdrawals();

      // then
      assertThat(page).containsExactly(first, second);
    }

    @Test
    void shouldGoOnAfterTheLastWithdrawalTheVenueAnsweredAbout() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willReturn(new VenueWithdrawalStatus.Pending());
      service.check(accepted.id());
      given(repository.findAwaitingConfirmationAfter(accepted.id(), PER_POLL)).willReturn(List.of(second));

      // when
      var page = service.openWithdrawals();

      // then
      assertThat(page).containsExactly(second);
    }

    @Test
    void shouldNotGoOnAfterAWithdrawalTheVenueCouldNotAnswerAbout() {
      // given
      var accepted = acceptedWithdrawal();
      given(repository.findById(accepted.id())).willReturn(Optional.of(accepted));
      given(venue.status(accepted.order(), REQUESTED_AT)).willThrow(VenueServerException.noAnswer("Binance", DOWN));
      service.check(accepted.id());
      given(repository.findAwaitingConfirmationAfter(null, PER_POLL)).willReturn(List.of(accepted.id()));

      // when
      var page = service.openWithdrawals();

      // then
      assertThat(page).containsExactly(accepted.id());
    }

    @Test
    void shouldStartAgainFromTheOldestOnceNoneIsLeft() {
      // given
      var completed = completedWithdrawal();
      given(repository.findById(completed.id())).willReturn(Optional.of(completed));
      service.check(completed.id());
      given(repository.findAwaitingConfirmationAfter(completed.id(), PER_POLL)).willReturn(List.of());
      given(repository.findAwaitingConfirmationAfter(null, PER_POLL)).willReturn(List.of(first));

      // when
      var page = service.openWithdrawals();

      // then
      assertThat(page).containsExactly(first);
    }
  }
}
