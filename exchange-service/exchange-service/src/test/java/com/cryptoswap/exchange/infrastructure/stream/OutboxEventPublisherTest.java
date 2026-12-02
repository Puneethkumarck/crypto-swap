package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.SOME_STATUS_CHANGE_TIME;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_DEPOSIT_RECEIVED_POSTING;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.infrastructure.stream.mapper.ExchangeEventMapper;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import io.namastack.outbox.Outbox;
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
    // when
    publisher.publish(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING,
      SOME_STATUS_CHANGE_TIME));

    // then
    then(outbox).should().schedule(confirmingStatusChanged(SOME_EXCHANGE_ID, SOME_STATUS_CHANGE_TIME),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheDepositReceivedPostingKeyedByTheExchangeId() {
    // when
    publisher
      .publish(new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));

    // then
    then(outbox).should().schedule(SOME_DEPOSIT_RECEIVED_POSTING, SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskComplianceServiceToScreenTheDepositKeyedByTheExchangeId() {
    // when
    publisher.publish(new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC)));

    // then
    then(outbox).should().schedule(SOME_DEPOSIT_SCREENING_REQUEST, SOME_EXCHANGE_ID.toString());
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
