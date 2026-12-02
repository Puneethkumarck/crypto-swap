package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCommandHandlerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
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
