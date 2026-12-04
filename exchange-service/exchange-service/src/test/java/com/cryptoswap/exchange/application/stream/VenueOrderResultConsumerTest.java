package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.application.stream.mapper.VenueOrderResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import com.cryptoswap.venue.api.model.Asset;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// A Venue Order result goes to the Exchange's Workflow (#26); one that breaks the contract is not retried.
@ExtendWith(MockitoExtension.class)
class VenueOrderResultConsumerTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

  @Mock
  private EventHandler<VenueOrderSettled> handler;

  private VenueOrderResultConsumer consumer;

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @BeforeEach
  void setUp() {
    consumer = new VenueOrderResultConsumer(FACTORY.getValidator(), handler,
      Mappers.getMapper(VenueOrderResultMapper.class));
  }

  @Test
  void shouldHandTheResultToTheExchange() {
    // when
    consumer.accept(partFilledOrderResult(SOME_EXCHANGE_ID).build());

    // then
    then(handler).should().handle(new VenueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, PART_FILLED_ORDER));
  }

  @Test
  void shouldNotRetryAResultThatBreaksTheContract() {
    // given
    var result = partFilledOrderResult(SOME_EXCHANGE_ID).sold(amountOf("-0.3", Asset.BTC)).build();

    // when / then
    assertThatThrownBy(() -> consumer.accept(result))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasRootCauseMessage("A Venue Order's sold is never negative, got -0.3 BTC");
    then(handler).shouldHaveNoInteractions();
  }
}
