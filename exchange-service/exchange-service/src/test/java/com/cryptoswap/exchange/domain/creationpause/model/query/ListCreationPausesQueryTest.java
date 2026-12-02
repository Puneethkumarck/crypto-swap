package com.cryptoswap.exchange.domain.creationpause.model.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ListCreationPausesQueryTest {

  @Test
  void shouldAcceptTheLargestPage() {
    // when
    var actual = new ListCreationPausesQuery(0, 100);

    // then
    assertThat(actual.size()).isEqualTo(100);
  }

  @Test
  void shouldAcceptTheLastPage() {
    // when
    var actual = new ListCreationPausesQuery(21_474_836, 100);

    // then
    assertThat(actual.page()).isEqualTo(ListCreationPausesQuery.MAX_PAGE);
  }

  @ParameterizedTest
  @CsvSource({"-1, 20, 'A page is 0 to 21474836, got -1'", "21474837, 1, 'A page is 0 to 21474836, got 21474837'",
    "0, 0, 'A page size is 1 to 100, got 0'", "0, 101, 'A page size is 1 to 100, got 101'"})
  void shouldRefuseAPageOutsideItsBounds(int page, int size, String message) {
    // when / then
    assertThatThrownBy(() -> new ListCreationPausesQuery(page, size))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage(message);
  }
}
