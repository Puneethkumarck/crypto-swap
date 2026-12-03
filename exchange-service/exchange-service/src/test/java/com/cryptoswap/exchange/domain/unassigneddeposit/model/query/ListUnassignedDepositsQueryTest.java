package com.cryptoswap.exchange.domain.unassigneddeposit.model.query;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ListUnassignedDepositsQueryTest {

  @ParameterizedTest
  @CsvSource({"0, 1", "0, 100", "21474836, 100"})
  void shouldTakeAPageWithinItsBounds(int page, int size) {
    // when / then
    assertThatCode(() -> new ListUnassignedDepositsQuery(page, size)).doesNotThrowAnyException();
  }

  @ParameterizedTest
  @CsvSource({"-1, 20", "21474837, 20", "0, 0", "0, 101"})
  void shouldRefuseAPageOutsideItsBounds(int page, int size) {
    // when / then
    assertThatThrownBy(() -> new ListUnassignedDepositsQuery(page, size))
      .isInstanceOf(IllegalArgumentException.class);
  }
}
