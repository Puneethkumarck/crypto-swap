package com.cryptoswap.venue.application.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorCodesTest {

  @Test
  void shouldPadEachCodeToFourDigits() {
    // when
    var codes = List.of(ErrorCodes.UNSUPPORTED_PAIR, ErrorCodes.UNKNOWN_ASSET, ErrorCodes.VENUE_UNAVAILABLE,
      ErrorCodes.INVALID_REQUEST, ErrorCodes.NO_SUCH_ROUTE, ErrorCodes.METHOD_NOT_ALLOWED, ErrorCodes.INTERNAL_ERROR,
      ErrorCodes.code(9999));

    // then
    assertThat(codes).containsExactly("CSW-VEN-0001", "CSW-VEN-0002", "CSW-VEN-0003", "CSW-VEN-0004",
      "CSW-VEN-0005", "CSW-VEN-0006", "CSW-VEN-0500", "CSW-VEN-9999");
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 10000})
  void shouldRefuseANumberOutsideFourDigits(int number) {
    // when / then
    assertThatThrownBy(() -> ErrorCodes.code(number))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An error code number is 0 to 9999, got " + number);
  }
}
