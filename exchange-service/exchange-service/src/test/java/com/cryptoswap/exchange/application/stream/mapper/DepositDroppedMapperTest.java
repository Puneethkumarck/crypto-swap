package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositDroppedNotification;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class DepositDroppedMapperTest {

  private final DepositDroppedMapper mapper = Mappers.getMapper(DepositDroppedMapper.class);

  @Test
  void shouldMapADropToTheExchangeAndTheTransfer() {
    // when
    var actual = mapper.toDomain(depositDroppedNotification(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).isEqualTo(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID));
  }

  @Test
  void shouldKeepADropWithNoExchangeId() {
    // when
    var actual = mapper.toDomain(depositDroppedNotification(null));

    // then
    assertThat(actual).isEqualTo(new DepositDropped(null, SOME_TRANSFER_ID));
  }
}
