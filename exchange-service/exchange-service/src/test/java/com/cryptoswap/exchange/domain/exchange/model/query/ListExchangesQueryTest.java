package com.cryptoswap.exchange.domain.exchange.model.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ListExchangesQueryTest {

  private static final String LONGEST_VALUE = "a".repeat(128);

  @Test
  void shouldAcceptTheLastPageOfTheLargestSize() {
    // when
    var actual = new ListExchangesQuery(null, null, null, null, 21_474_836, 100);

    // then
    assertThat(actual).isEqualTo(new ListExchangesQuery(null, null, null, null, ListExchangesQuery.MAX_PAGE,
      ListExchangesQuery.MAX_SIZE));
  }

  @Test
  void shouldAcceptTheLongestAddressAndHash() {
    // when
    var actual = new ListExchangesQuery(null, null, LONGEST_VALUE, LONGEST_VALUE, 0, 20);

    // then
    assertThat(actual.address()).isEqualTo(LONGEST_VALUE);
  }

  @ParameterizedTest
  @CsvSource({"-1, 20, 'A page is 0 to 21474836, got -1'", "21474837, 1, 'A page is 0 to 21474836, got 21474837'",
    "0, 0, 'A page size is 1 to 100, got 0'", "0, 101, 'A page size is 1 to 100, got 101'"})
  void shouldRefuseAPageOutsideItsBounds(int page, int size, String message) {
    // when / then
    assertThatThrownBy(() -> new ListExchangesQuery(null, null, null, null, page, size))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage(message);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ",
    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
  void shouldRefuseABlankOrTooLongAddress(String address) {
    // when / then
    assertThatThrownBy(() -> new ListExchangesQuery(null, null, address, null, 0, 20))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A search address is 1 to 128 characters, not blank");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ",
    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
  void shouldRefuseABlankOrTooLongTransactionHash(String transactionHash) {
    // when / then
    assertThatThrownBy(() -> new ListExchangesQuery(null, null, null, transactionHash, 0, 20))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A search transactionHash is 1 to 128 characters, not blank");
  }
}
