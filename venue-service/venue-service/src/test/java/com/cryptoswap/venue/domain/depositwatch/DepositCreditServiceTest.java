package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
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
    service = new DepositCreditService(repository, venue, commandHandler, new DepositWatchLimits(5, 7));
  }

  @Test
  void shouldListTheOpenWatchesOfOnePoll() {
    // given
    var ids = List.of(UUID.randomUUID(), UUID.randomUUID());
    given(repository.findWatching(7)).willReturn(ids);

    // when
    var actual = service.openWatches();

    // then
    assertThat(actual).isEqualTo(ids);
  }

  @Test
  void shouldHandACreditToTheCommandHandler() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT))
      .willReturn(new VenueDeposit.Credited(new BigDecimal("99.5")));

    // when
    service.check(watch.id());

    // then
    then(commandHandler).should().credit(watch.id(), new BigDecimal("99.5"));
  }

  @Test
  void shouldLeaveAPendingDepositAlone() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(Asset.USDT, TRANSACTION_HASH, REQUESTED_AT)).willReturn(new VenueDeposit.Pending());

    // when
    service.check(watch.id());

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldCountNothingAgainstTheWatchWhenTheVenueIsUnavailable() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(any(), any(), any())).willThrow(VenueUnavailableException.unexpectedAnswer("down"));

    // when
    service.check(watch.id());

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldCountNothingAgainstTheWatchWhenTheVenueRefusesUs() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(venue.deposit(any(), any(), any()))
      .willThrow(VenueRefusedException.refused("Binance", 401, new IllegalStateException()));

    // when
    service.check(watch.id());

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldNotAskTheVenueAboutAClosedWatch() {
    // given
    var credited = openWatch().credit(new CryptoAmount(BigDecimal.ONE, Asset.USDT), Clock.systemUTC());
    given(repository.findById(credited.id())).willReturn(Optional.of(credited));

    // when
    service.check(credited.id());

    // then
    then(venue).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }
}
