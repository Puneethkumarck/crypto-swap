package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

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

  // Watches that never credit cannot hold the head of the list: each poll takes the next page.
  @Test
  void shouldPageThroughTheOpenWatchesPollByPoll() {
    // given
    var first = UUID.randomUUID();
    var second = UUID.randomUUID();
    var third = UUID.randomUUID();
    given(repository.findWatchingAfter(null, 2)).willReturn(List.of(first, second));
    given(repository.findWatchingAfter(second, 2)).willReturn(List.of(third));

    // when
    var pages = List.of(service.openWatches(), service.openWatches(), service.openWatches());

    // then
    assertThat(pages).containsExactly(List.of(first, second), List.of(third), List.of(first, second));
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
