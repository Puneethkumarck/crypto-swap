package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchStatus;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositWatchCommandHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T08:00:00Z");

  @Mock
  private DepositWatchRepository repository;

  @Mock
  private EventPublisher<DepositCredited> publisher;

  private DepositWatchCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositWatchCommandHandler(repository, publisher, new DepositWatchLimits(2, 100),
      Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldOpenAWatchForANewReference() {
    // given
    var request = aWatchDeposit().build();
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.empty());
    given(repository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var saved = ArgumentCaptor.forClass(DepositWatch.class);

    // when
    handler.handle(request);

    // then
    then(repository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id")
      .isEqualTo(DepositWatch.open(request, Clock.fixed(NOW, ZoneOffset.UTC)));
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingForARedeliveredRequest() {
    // given
    var request = aWatchDeposit().build();
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.of(openWatch(request)));

    // when
    handler.handle(request);

    // then
    then(repository).should(never()).save(any());
  }

  @Test
  void shouldChangeNothingForARequestRedeliveredAfterTheCredit() {
    // given
    var request = aWatchDeposit().build();
    var credited = openWatch(request).credit(new CryptoAmount(BigDecimal.TEN, Asset.USDT), Clock.systemUTC());
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.of(credited));

    // when
    handler.handle(request);

    // then
    then(repository).should(never()).save(any());
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAReferenceUsedForAnotherDeposit() {
    // given
    var request = aWatchDeposit().build();
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.of(openWatch(request)));
    var other = aWatchDeposit().transactionHash("0x" + "00".repeat(32)).build();

    // when / then
    assertThatThrownBy(() -> handler.handle(other))
      .isInstanceOf(IdempotencyException.class)
      .hasMessageStartingWith("Reference " + request.idempotencyReference() + " already watches another deposit");
    then(repository).should(never()).save(any());
  }

  @Test
  void shouldCloseTheWatchAndPublishTheCredit() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.credit(watch.id(), new BigDecimal("1250.50"));

    // then
    then(publisher).should().publish(new DepositCredited(watch.exchangeId(), watch.idempotencyReference(),
      Asset.USDT, watch.transactionHash(), new CryptoAmount(new BigDecimal("1250.5"), Asset.USDT), NOW));
  }

  @Test
  void shouldDoNothingForAWatchNoLongerOpen() {
    // given
    var credited = openWatch().credit(new CryptoAmount(BigDecimal.ONE, Asset.USDT), Clock.systemUTC());
    given(repository.findById(credited.id())).willReturn(Optional.of(credited));

    // when
    handler.credit(credited.id(), BigDecimal.ONE);

    // then
    then(repository).should(never()).save(any());
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldDoNothingForAnUnknownWatch() {
    // given
    var id = UUID.randomUUID();
    given(repository.findById(id)).willReturn(Optional.empty());

    // when
    handler.credit(id, BigDecimal.ONE);

    // then
    then(repository).should(never()).save(any());
  }

  @Test
  void shouldCountACreditWithMoreDecimalsThanTheAssetAsAFailedCheck() {
    // given
    var watch = openWatch();
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var saved = ArgumentCaptor.forClass(DepositWatch.class);

    // when
    handler.credit(watch.id(), new BigDecimal("1.0000001"));

    // then
    then(repository).should().save(saved.capture());
    assertThat(saved.getValue().failedChecks()).isEqualTo(1);
    assertThat(saved.getValue().status()).isEqualTo(DepositWatchStatus.WATCHING);
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldFailTheWatchAtTheLimitOfFailedChecks() {
    // given
    var watch = openWatch().recordFailedCheck(2);
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var saved = ArgumentCaptor.forClass(DepositWatch.class);

    // when
    handler.credit(watch.id(), BigDecimal.ZERO);

    // then
    then(repository).should().save(saved.capture());
    assertThat(saved.getValue().status()).isEqualTo(DepositWatchStatus.FAILED);
    then(publisher).shouldHaveNoInteractions();
  }
}
