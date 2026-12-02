package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.searchViewRowOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.summaryOf;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositJson;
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
  void shouldListASearchRowWithItsDepositsTransactionHash() {
    // given
    var exchange = confirmedExchange();

    // when
    var actual = mapper.toSummary(searchViewRowOf(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(summaryOf(exchange));
  }

  @Test
  void shouldListASearchRowWithNoDeposit() {
    // given
    var exchange = createdExchange();

    // when
    var actual = mapper.toSummary(searchViewRowOf(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(summaryOf(exchange));
  }

  @Test
  void shouldReadBackTheDepositItWrote() {
    // given
    var exchange = confirmedExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheDepositAsOneJsonValueWithTheAmountAsText() {
    // given
    var expected = new DepositJson(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, "0.5", Asset.BTC, 1, 2);

    // when
    var actual = mapper.toEntity(confirmingExchange()).getDeposit();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadNoDepositAsNoDeposit() {
    // given
    var entity = mapper.toEntity(createdExchange());

    // when
    var actual = mapper.toDomain(entity).deposit();

    // then
    assertThat(actual).isNull();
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
