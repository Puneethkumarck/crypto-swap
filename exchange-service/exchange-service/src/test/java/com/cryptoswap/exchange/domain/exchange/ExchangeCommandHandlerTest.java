package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCommandHandlerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @Nested
  class WhenCreating {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS,
        new ExchangeStateUpdater(), SOME_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishItsCreation() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id")))
        .willAnswer(invocation -> invocation.getArgument(0));

      // when
      handler.create(NEW_EXCHANGE);

      // then
      then(exchanges).should().save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"));
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldPublishNothingWhenTheExchangeIsAlreadyRecorded() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      var duplicate = ExchangeAlreadyExistsException.of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"))).willThrow(duplicate);

      // when / then
      assertThatThrownBy(() -> handler.create(NEW_EXCHANGE))
        .isSameAs(duplicate);
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRecordingADeposit {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS,
        new ExchangeStateUpdater(), SOME_DEPOSIT_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInConfirmingAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = depositSeen(created, seenDeposit(0), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0));

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSaveOnceAndPublishEachChangeInOrderWhenConfirmedAtFirstSight() {
      // given
      var created = createdExchange();
      var changes = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldReportTheDepositConfirmed() {
      // given
      var confirming = confirmingExchange();
      var change = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldWriteNothingWhenTheSameDepositIsRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(1));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillReportAConfirmedDepositWhenNothingChanges() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldWriteNothingForAnIrregularDeposit() {
      // given
      var wrongAsset = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAsset);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillReportWaitingForAnIrregularDeposit() {
      // given
      var wrongAsset = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, wrongAsset);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0)))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenExpiring {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, new ExchangeStateUpdater(), SOME_EXPIRY_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInExpiredAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldAnswerWhenTheLateDepositWindowEnds() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillAnswerWhenTheLateDepositWindowEndsWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingOnceADepositIsRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.expire(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }
}
