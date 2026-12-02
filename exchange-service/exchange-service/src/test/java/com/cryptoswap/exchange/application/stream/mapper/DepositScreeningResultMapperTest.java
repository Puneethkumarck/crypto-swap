package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningDecision;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreened;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

class DepositScreeningResultMapperTest {

  private final DepositScreeningResultMapper mapper = Mappers.getMapper(DepositScreeningResultMapper.class);

  @Test
  void shouldMapADecisionToTheDomain() {
    // when
    var actual = mapper.toDomain(depositScreeningDecision(SOME_EXCHANGE_ID, Decision.HOLD));

    // then
    assertThat(actual).isEqualTo(new DepositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE,
      ScreeningDecision.HOLD));
  }

  @ParameterizedTest
  @CsvSource({"PROCEED,PROCEED", "HOLD,HOLD", "REFUSE,REFUSE"})
  void shouldMapEachDecisionByItsName(Decision decision, ScreeningDecision expected) {
    // when
    var actual = mapper.toDomain(decision);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAResultWithNoExchangeId() {
    // given
    var result = new DepositScreeningDecision(null, SOME_SCREENING_REFERENCE, Decision.HOLD);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A screening decision has no Exchange ID");
  }

  @Test
  void shouldRefuseAResultWithNoReference() {
    // given
    var result = new DepositScreeningDecision(SOME_EXCHANGE_ID, null, Decision.HOLD);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A screening decision has no reference");
  }

  @Test
  void shouldRefuseAResultWithNoDecision() {
    // given
    var result = new DepositScreeningDecision(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, null);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A screening decision has no decision");
  }
}
