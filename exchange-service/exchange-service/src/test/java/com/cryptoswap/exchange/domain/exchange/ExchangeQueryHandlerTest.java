package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeQueryHandlerTest {

  @Mock
  private ExchangeRepository exchanges;

  @InjectMocks
  private ExchangeQueryHandler handler;

  @Test
  void shouldAnswerTheExchange() {
    // given
    var exchange = createdExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

    // when
    var actual = handler.get(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldThrowWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.get(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }
}
