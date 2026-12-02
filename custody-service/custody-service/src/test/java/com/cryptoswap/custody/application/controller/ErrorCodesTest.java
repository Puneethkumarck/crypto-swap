package com.cryptoswap.custody.application.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorCodesTest {

  @Test
  void shouldNumberEachKindOfFailure() {
    // when
    var codes = List.of(ErrorCodes.INVALID_REQUEST, ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY,
      ErrorCodes.EXCHANGE_HOLDS_ANOTHER_ASSET, ErrorCodes.INTERNAL_ERROR, ErrorCodes.ROUTE_NOT_SUPPORTED,
      ErrorCodes.CUSTODY_VENDOR_UNAVAILABLE, ErrorCodes.WEBHOOK_SIGNATURE_INVALID, ErrorCodes.CHANGED_CONCURRENTLY);

    // then
    assertThat(codes).containsExactly("CSW-CUS-0001", "CSW-CUS-0002", "CSW-CUS-0003", "CSW-CUS-0004",
      "CSW-CUS-0005", "CSW-CUS-0006", "CSW-CUS-0007", "CSW-CUS-0008");
  }

  @Test
  void shouldPadToFourDigits() {
    // when / then
    assertThat(ErrorCodes.code(9999)).isEqualTo("CSW-CUS-9999");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1, 10000})
  void shouldRefuseANumberOutsideFourDigits(int number) {
    // when / then
    assertThatThrownBy(() -> ErrorCodes.code(number))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An error code number is 1 to 9999, not " + number);
  }
}
