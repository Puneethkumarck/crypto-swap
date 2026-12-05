package com.cryptoswap.exchange.application.controller;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.application.controller.guest.mapper.GuestMapper;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsExchangeMapper;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

// ADR-0027: an Exchange carries its creator's IP key, and nothing it is shown as or announced by carries it.
class CreationIpKeyKeptInsideTest {

  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void shouldLeaveTheKeyOutOfTheCreationEvent() {
    // when
    var actual = json.writeValueAsString(Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK).event());

    // then
    assertThat(actual).doesNotContain(SOME_IP_KEY.value());
  }

  @Test
  void shouldLeaveTheKeyOutOfTheGuestAnswer() {
    // when
    var actual = json.writeValueAsString(Mappers.getMapper(GuestMapper.class).toResponse(createdExchange()));

    // then
    assertThat(actual).doesNotContain(SOME_IP_KEY.value()).doesNotContainIgnoringCase("ipKey");
  }

  @Test
  void shouldLeaveTheKeyOutOfTheOpsConsoleAnswer() {
    // when
    var actual = json.writeValueAsString(Mappers.getMapper(OpsExchangeMapper.class).toResponse(createdExchange()));

    // then
    assertThat(actual).doesNotContain(SOME_IP_KEY.value()).doesNotContainIgnoringCase("ipKey");
  }
}
