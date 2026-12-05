package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.completedWithdrawal;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.application.stream.mapper.WithdrawalResultMapper;
import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// A withdrawal result goes to the Exchange's Workflow (#28); one that breaks the contract is not retried.
@ExtendWith(MockitoExtension.class)
class WithdrawalResultConsumerTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

  @Mock
  private EventHandler<PayoutSettled> handler;

  private WithdrawalResultConsumer consumer;

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @BeforeEach
  void setUp() {
    consumer = new WithdrawalResultConsumer(FACTORY.getValidator(), handler,
      Mappers.getMapper(WithdrawalResultMapper.class));
  }

  @Test
  void shouldHandTheResultToTheExchange() {
    // when
    consumer.accept(completedWithdrawal(SOME_EXCHANGE_ID, "8.07470021", "0.0004"));

    // then
    then(handler).should().handle(new PayoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT));
  }

  @Test
  void shouldNotRetryAResultThatBreaksTheContract() {
    // given
    var result = completedWithdrawal(SOME_EXCHANGE_ID, "8.07470021", "8.07470021");

    // when / then
    assertThatThrownBy(() -> consumer.accept(result))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasRootCauseMessage("A payout's fee is at least 0 and below 8.07470021 ETH, got 8.07470021 ETH");
    then(handler).shouldHaveNoInteractions();
  }
}
