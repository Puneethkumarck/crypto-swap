package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import io.namastack.outbox.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

  @Mock
  private Outbox outbox;

  @InjectMocks
  private OutboxEventPublisher publisher;

  @Test
  void shouldAskForTheWorkflowOfACreatedExchangeKeyedByItsExchangeId() {
    // when
    publisher.publish(new ExchangeCreated(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));

    // then
    then(outbox).should().schedule(new ExchangeWorkflowStart(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldWriteNothingForATransitionWithNoEvent() {
    // when
    publisher.publish(null);

    // then
    then(outbox).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnEventWithNoOutboxEntry() {
    // given
    StateChangedEvent unknown = new Unknown(SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(() -> publisher.publish(unknown))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbox entry for Unknown");
    then(outbox).shouldHaveNoInteractions();
  }

  private record Unknown(UUID publicId) implements StateChangedEvent {
  }
}
