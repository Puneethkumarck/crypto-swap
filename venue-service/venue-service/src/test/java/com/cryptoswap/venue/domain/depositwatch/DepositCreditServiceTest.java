package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.DepositCreditService.CheckOutcome;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositCreditServiceTest {

  @Mock
  private DepositWatchRepository repository;

  @Mock
  private VenueDeposits venue;

  @Mock
  private DepositWatchCommandHandler commandHandler;

  private DepositCreditService service;

  @BeforeEach
  void setUp() {
    service = new DepositCreditService(repository, venue, commandHandler, new DepositWatchLimits(5, 2));
  }

  // Watches that never credit cannot hold the head of the list: each poll goes on after the last
  // watch asked about, and starts again from the first once none is left.
  @Test
  void shouldPageOnFromTheLastWatchAskedAbout() {
    // given
    var first = openWatch(aWatchDeposit().idempotencyReference("a").build());
    var second = openWatch(aWatchDeposit().idempotencyReference("b").build());
    var third = openWatch(aWatchDeposit().idempotencyReference("c").build());
    given(repository.findWatchingAfter(null, 2)).willReturn(List.of(first.id(), second.id()));
    given(repository.findWatchingAfter(second.id(), 2)).willReturn(List.of(third.id()));
    given(repository.findWatchingAfter(third.id(), 2)).willReturn(List.of());
    given(repository.findById(first.id())).willReturn(Optional.of(first));
    given(repository.findById(second.id())).willReturn(Optional.of(second));
    given(repository.findById(third.id())).willReturn(Optional.of(third));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT)).willReturn(new VenueDeposit.Pending());

    // when
    var pages = List.of(askAll(), askAll(), askAll());

    // then
    assertThat(pages).containsExactly(List.of(first.id(), second.id()), List.of(third.id()),
      List.of(first.id(), second.id()));
  }

  // A poll the Venue stops goes on, next time, from the watch it could not ask about.
  @Test
  void shouldAskAgainFromTheWatchTheVenueDidNotAnswer() {
    // given
    var first = openWatch(aWatchDeposit().idempotencyReference("a").build());
    var second = openWatch(aWatchDeposit().idempotencyReference("b").build());
    given(repository.findWatchingAfter(null, 2)).willReturn(List.of(first.id(), second.id()));
    given(repository.findWatchingAfter(first.id(), 2)).willReturn(List.of(second.id()));
    given(repository.findById(first.id())).willReturn(Optional.of(first));
    given(repository.findById(second.id())).willReturn(Optional.of(second));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT)).willReturn(new VenueDeposit.Pending())
      .willThrow(VenueUnavailableException.unexpectedAnswer("down"));
    service.check(service.openWatches().getFirst());
    service.check(second.id());

    // when
    var next = service.openWatches();

    // then
    assertThat(next).containsExactly(second.id());
  }

  // A watch whose credit cannot be saved, poll after poll, does not keep the poll from the others.
  @Test
  void shouldGoOnPastAWatchWhoseAnswerCouldNotBeHandled() {
    // given
    var first = openWatch(aWatchDeposit().idempotencyReference("a").build());
    var second = openWatch(aWatchDeposit().idempotencyReference("b").build());
    given(repository.findWatchingAfter(null, 2)).willReturn(List.of(first.id(), second.id()));
    given(repository.findWatchingAfter(first.id(), 2)).willReturn(List.of(second.id()));
    given(repository.findById(first.id())).willReturn(Optional.of(first));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willReturn(new VenueDeposit.Credited(BigDecimal.TEN));
    willThrow(new IllegalStateException("cannot save")).given(commandHandler).credit(first.id(), BigDecimal.TEN);
    var page = service.openWatches();
    assertThatThrownBy(() -> service.check(page.getFirst())).isInstanceOf(IllegalStateException.class);

    // when
    var next = service.openWatches();

    // then
    assertThat(next).containsExactly(second.id());
  }

  @Test
  void shouldCountAnUnusableAnswerAgainstTheWatch() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willReturn(new VenueDeposit.Unusable("no amount"));

    // when
    var outcome = service.check(watch.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
    then(commandHandler).should().recordFailedCheck(watch.id(), "no amount");
  }

  // Asks about every watch of the next page, as the poll job does when the Venue answers.
  private List<UUID> askAll() {
    var page = service.openWatches();
    page.forEach(service::check);
    return page;
  }

  @Test
  void shouldHandACreditToTheCommandHandler() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willReturn(new VenueDeposit.Credited(new BigDecimal("99.5")));

    // when
    var outcome = service.check(watch.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
    then(commandHandler).should().credit(watch.id(), new BigDecimal("99.5"));
  }

  @Test
  void shouldLeaveAPendingDepositAlone() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT)).willReturn(new VenueDeposit.Pending());

    // when
    var outcome = service.check(watch.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldReportAnUnavailableVenueAndCountNothingAgainstTheWatch() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willThrow(VenueUnavailableException.unexpectedAnswer("down"));

    // when
    var outcome = service.check(watch.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.VENUE_DOWN);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldReportAVenueThatRefusesUsAndCountNothingAgainstTheWatch() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willThrow(VenueRefusedException.refused("Binance", 401, new IllegalStateException()));

    // when
    var outcome = service.check(watch.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.VENUE_DOWN);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldNotAskTheVenueAboutAClosedWatch() {
    // given
    var credited = openWatch().credit(BigDecimal.ONE, Clock.systemUTC()).depositWatch();
    given(repository.findById(credited.id())).willReturn(Optional.of(credited));

    // when
    var outcome = service.check(credited.id());

    // then
    assertThat(outcome).isEqualTo(CheckOutcome.CHECKED);
    then(venue).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }
}
