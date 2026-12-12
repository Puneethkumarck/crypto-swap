package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.application.stream.mapper.PostingResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPosted;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import java.util.UUID;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostingResultConsumerTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final String WRITE_OFF_REFERENCE = "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:WRITE_OFF_POSTING_TRIGGERED:2";
  private static final String EXCHANGE_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_POSTING_TRIGGERED";
  private static final com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome POSTED = com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome.POSTED;

  @Mock
  private EventHandler<DepositPosted> exchangeHandler;
  @Mock
  private EventHandler<UnassignedDepositPosted> unassignedHandler;
  @Mock
  private EventHandler<WriteOffPosted> writeOffHandler;

  private PostingResultConsumer consumer;

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @BeforeEach
  void setUp() {
    consumer = new PostingResultConsumer(FACTORY.getValidator(), exchangeHandler, unassignedHandler,
      writeOffHandler, Mappers.getMapper(PostingResultMapper.class));
  }

  @Test
  void shouldHandAWriteOffsResultWithAnExchangeIdToTheWriteOff() {
    // when
    consumer.accept(result(SOME_EXCHANGE_ID, null, WRITE_OFF_REFERENCE));

    // then
    then(writeOffHandler).should().handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, WRITE_OFF_REFERENCE, POSTED));
    then(exchangeHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandAWriteOffsResultWithOnlyADepositAddressToTheWriteOff() {
    // when
    consumer.accept(result(null, UNASSIGNED_ADDRESS, WRITE_OFF_REFERENCE));

    // then
    then(writeOffHandler).should().handle(new WriteOffPosted(null, UNASSIGNED_ADDRESS, WRITE_OFF_REFERENCE, POSTED));
    then(unassignedHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldStillHandAnExchangesResultToTheExchange() {
    // when
    consumer.accept(result(SOME_EXCHANGE_ID, null, EXCHANGE_REFERENCE));

    // then
    then(exchangeHandler).should().handle(new DepositPosted(SOME_EXCHANGE_ID, EXCHANGE_REFERENCE, POSTED));
    then(writeOffHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldStillHandAnUnassignedDepositsResultToTheDeposit() {
    // given
    var reference = "transfer-1:" + UNASSIGNED_ADDRESS + ":DEPOSIT_POSTING_TRIGGERED";

    // when
    consumer.accept(result(null, UNASSIGNED_ADDRESS, reference));

    // then
    then(unassignedHandler).should().handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, reference, POSTED));
    then(writeOffHandler).shouldHaveNoInteractions();
  }

  private static PostingProcessedEvent result(@Nullable UUID exchangeId, @Nullable String depositAddress,
    String reference) {
    return new PostingProcessedEvent(exchangeId, depositAddress, reference, PostingOutcome.POSTED, UUID.randomUUID(),
      null);
  }
}
