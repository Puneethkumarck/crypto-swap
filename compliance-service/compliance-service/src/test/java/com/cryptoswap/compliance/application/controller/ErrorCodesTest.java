package com.cryptoswap.compliance.application.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorCodesTest {

  @ParameterizedTest
  @CsvSource({"0, CSW-CMP-0000", "1, CSW-CMP-0001", "42, CSW-CMP-0042", "500, CSW-CMP-0500", "9999, CSW-CMP-9999"})
  void shouldZeroPadACodeToFourDigits(int number, String expected) {
    // when
    var actual = ErrorCodes.code(number);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 10000})
  void shouldRefuseANumberOutsideFourDigits(int number) {
    // when / then
    assertThatThrownBy(() -> ErrorCodes.code(number))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An error code number is 0 to 9999, got %d".formatted(number));
  }

  @Test
  void shouldGiveEachKindOfFailureItsOwnCode() {
    // when
    var actual = List.of(ErrorCodes.INVALID_REQUEST, ErrorCodes.NOT_ADMITTED, ErrorCodes.ROUTE_NOT_FOUND,
      ErrorCodes.METHOD_NOT_ALLOWED, ErrorCodes.UNSUPPORTED_MEDIA_TYPE, ErrorCodes.REQUEST_NOT_SERVED,
      ErrorCodes.SCREENING_PROVIDER_REFUSED, ErrorCodes.IDEMPOTENCY_KEY_REUSED, ErrorCodes.INTERNAL_ERROR);

    // then
    assertThat(actual).containsExactly("CSW-CMP-0001", "CSW-CMP-0002", "CSW-CMP-0003", "CSW-CMP-0004",
      "CSW-CMP-0005", "CSW-CMP-0006", "CSW-CMP-0007", "CSW-CMP-0008", "CSW-CMP-0500");
  }
}
