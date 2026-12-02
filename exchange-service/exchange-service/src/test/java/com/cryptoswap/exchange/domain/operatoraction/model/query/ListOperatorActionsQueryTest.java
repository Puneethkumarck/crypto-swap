package com.cryptoswap.exchange.domain.operatoraction.model.query;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_CREATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ListOperatorActionsQueryTest {

  @Test
  void shouldAcceptTheLargestPage() {
    // when
    var actual = new ListOperatorActionsQuery(BTC_ETH_CREATION, 0, 100);

    // then
    assertThat(actual.size()).isEqualTo(100);
  }

  @Test
  void shouldAcceptTheLastPage() {
    // when
    var actual = new ListOperatorActionsQuery(BTC_ETH_CREATION, 21_474_836, 100);

    // then
    assertThat(actual.page()).isEqualTo(ListOperatorActionsQuery.MAX_PAGE);
  }

  @ParameterizedTest
  @CsvSource({"-1, 20, 'A page is 0 to 21474836, got -1'", "21474837, 1, 'A page is 0 to 21474836, got 21474837'",
    "2147483647, 100, 'A page is 0 to 21474836, got 2147483647'", "0, 0, 'A page size is 1 to 100, got 0'",
    "0, 101, 'A page size is 1 to 100, got 101'"})
  void shouldRefuseAPageOutsideItsBounds(int page, int size, String message) {
    // when / then
    assertThatThrownBy(() -> new ListOperatorActionsQuery(BTC_ETH_CREATION, page, size))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage(message);
  }
}
