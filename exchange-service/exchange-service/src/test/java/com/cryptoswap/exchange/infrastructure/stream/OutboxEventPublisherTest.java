package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.infrastructure.stream.mapper.ExchangeEventMapper;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import io.namastack.outbox.Outbox;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

  @Mock
  private Outbox outbox;

  private OutboxEventPublisher publisher;

  @BeforeEach
  void setUp() {
    publisher = new OutboxEventPublisher(outbox, Mappers.getMapper(ExchangeEventMapper.class));
  }

  @Test
  void shouldAskForTheWorkflowOfACreatedExchangeKeyedByItsExchangeId() {
    // when
    publisher.publish(new ExchangeCreated(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));

    // then
    then(outbox).should().schedule(new ExchangeWorkflowStart(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldPublishAStatusChangeAsItsContractKeyedByTheExchangeId() {
    // given
    var changedAt = Instant.parse("2026-12-02T11:15:30.123456Z");

    // when
    publisher.publish(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING, changedAt));

    // then
    then(outbox).should().schedule(new ExchangeStatusChangedEvent(SOME_EXCHANGE_ID, ExchangeStatus.CONFIRMING,
      changedAt), SOME_EXCHANGE_ID.toString());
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
