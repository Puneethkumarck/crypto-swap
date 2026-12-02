package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ExchangeEntityMapperTest {

  private final ExchangeEntityMapper mapper = Mappers.getMapper(ExchangeEntityMapper.class);

  @Test
  void shouldReadBackTheExchangeItWrote() {
    // given
    var exchange = createdExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheCurrentStageBesideTheHistory() {
    // when
    var actual = mapper.toEntity(createdExchange()).getStage();

    // then
    assertThat(actual).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldReadBackTheCreationRequestItWrote() {
    // when
    var actual = mapper.toDomain(mapper.toEntity(SOME_CREATION_REQUEST));

    // then
    assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
  }

  @Test
  void shouldGiveACreationRequestRowATimeOrderedId() {
    // when
    var actual = mapper.toEntity(SOME_CREATION_REQUEST).getId();

    // then
    assertThat(actual).isNotNull().extracting(UUID::version).isEqualTo(7);
  }
}
