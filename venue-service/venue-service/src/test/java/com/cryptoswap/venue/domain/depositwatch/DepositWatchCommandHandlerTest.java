package com.cryptoswap.venue.domain.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch.Status;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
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
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Mock
  private DepositWatchRepository repository;

  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private DepositWatchCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositWatchCommandHandler(repository, publisher, new DepositWatchLimits(2, 100), CLOCK);
  }

  @Test
  void shouldOpenAWatchForANewReference() {
    // given
    var request = aWatchDeposit().build();
    var saved = ArgumentCaptor.forClass(DepositWatch.class);
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.empty());
    given(repository.save(saved.capture())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.handle(request);

    // then
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id", "publicId")
      .isEqualTo(DepositWatch.createNew(request, CLOCK));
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
    then(repository).should().findByReference(request.idempotencyReference());
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldChangeNothingForARequestRedeliveredAfterTheCredit() {
    // given
    var request = aWatchDeposit().build();
    var credited = openWatch(request).credit(BigDecimal.TEN, CLOCK).depositWatch();
    given(repository.findByReference(request.idempotencyReference())).willReturn(Optional.of(credited));

    // when
    handler.handle(request);

    // then
    then(repository).should().findByReference(request.idempotencyReference());
    then(repository).shouldHaveNoMoreInteractions();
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
    then(repository).should().findByReference(request.idempotencyReference());
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldCloseTheWatchAndPublishTheCredit() {
    // given
    var watch = openWatch();
    var saved = ArgumentCaptor.forClass(DepositWatch.class);
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(saved.capture())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.credit(watch.id(), new BigDecimal("1250.50"));

    // then
    assertThat(saved.getValue().getCurrentState()).isEqualTo(Status.CREDITED);
    then(publisher).should()
      .publish(new DepositCredited(watch.publicId(), watch.exchangeId(), watch.idempotencyReference(),
        Asset.USDT, watch.transactionHash(), new CryptoAmount(new BigDecimal("1250.5"), Asset.USDT), NOW));
  }

  @Test
  void shouldDoNothingForAWatchNoLongerOpen() {
    // given
    var credited = openWatch().credit(BigDecimal.ONE, CLOCK).depositWatch();
    given(repository.findById(credited.id())).willReturn(Optional.of(credited));

    // when
    handler.credit(credited.id(), BigDecimal.ONE);

    // then
    then(repository).should().findById(credited.id());
    then(repository).shouldHaveNoMoreInteractions();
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
    then(repository).should().findById(id);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldCountACreditWithMoreDecimalsThanTheAssetAsAFailedCheck() {
    // given
    var watch = openWatch();
    var saved = ArgumentCaptor.forClass(DepositWatch.class);
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(saved.capture())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.credit(watch.id(), new BigDecimal("1.0000001"));

    // then
    assertThat(saved.getValue()).isEqualTo(watch.recordFailedCheck(2, DepositWatchCommandHandler.UNUSABLE_CREDIT, CLOCK)
      .depositWatch());
    assertThat(saved.getValue().getCurrentState()).isEqualTo(Status.WATCHING);
    then(publisher).should().publish(null);
  }

  @Test
  void shouldCountAFailedCheckReportedByTheVenue() {
    // given
    var watch = openWatch();
    var saved = ArgumentCaptor.forClass(DepositWatch.class);
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(saved.capture())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.recordFailedCheck(watch.id(), "no amount");

    // then
    assertThat(saved.getValue()).isEqualTo(watch.recordFailedCheck(2, DepositWatchCommandHandler.UNUSABLE_CREDIT, CLOCK)
      .depositWatch());
  }

  @Test
  void shouldCountNoFailedCheckAgainstAWatchNoLongerOpen() {
    // given
    var credited = openWatch().credit(BigDecimal.ONE, CLOCK).depositWatch();
    given(repository.findById(credited.id())).willReturn(Optional.of(credited));

    // when
    handler.recordFailedCheck(credited.id(), "no amount");

    // then
    then(repository).should().findById(credited.id());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldFailTheWatchAtTheLimitOfFailedChecks() {
    // given
    var watch = openWatch().recordFailedCheck(2, DepositWatchCommandHandler.UNUSABLE_CREDIT, CLOCK).depositWatch();
    var saved = ArgumentCaptor.forClass(DepositWatch.class);
    given(repository.findById(watch.id())).willReturn(Optional.of(watch));
    given(repository.save(saved.capture())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.credit(watch.id(), BigDecimal.ZERO);

    // then
    assertThat(saved.getValue()).isEqualTo(watch.recordFailedCheck(2, DepositWatchCommandHandler.UNUSABLE_CREDIT, CLOCK)
      .depositWatch());
    assertThat(saved.getValue().getCurrentState()).isEqualTo(Status.FAILED);
    then(publisher).should().publish(null);
  }
}
