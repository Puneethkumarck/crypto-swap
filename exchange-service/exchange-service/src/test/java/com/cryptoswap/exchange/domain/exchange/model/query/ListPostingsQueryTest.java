package com.cryptoswap.exchange.domain.exchange.model.query;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ListPostingsQueryTest {

  @Test
  void shouldAcceptTheLastPageOfTheLargestSize() {
    // when
    var actual = new ListPostingsQuery(SOME_EXCHANGE_ID, 21_474_836, 100);

    // then
    assertThat(actual).isEqualTo(new ListPostingsQuery(SOME_EXCHANGE_ID, ListPostingsQuery.MAX_PAGE,
      ListPostingsQuery.MAX_SIZE));
  }

  @ParameterizedTest
  @CsvSource({"-1, 20, 'A page is 0 to 21474836, got -1'", "21474837, 1, 'A page is 0 to 21474836, got 21474837'",
    "0, 0, 'A page size is 1 to 100, got 0'", "0, 101, 'A page size is 1 to 100, got 101'"})
  void shouldRefuseAPageOutsideItsBounds(int page, int size, String message) {
    // when / then
    assertThatThrownBy(() -> new ListPostingsQuery(SOME_EXCHANGE_ID, page, size))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage(message);
  }
}
