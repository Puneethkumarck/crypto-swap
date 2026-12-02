package com.cryptoswap.custody.application.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.ApiError;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

  private static final String ERROR_DOCS = "https://docs.crypto-swap.invalid/errors";

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler(ERROR_DOCS);

  // A request whose change lost the race on a record's version, such as a webhook a concurrent one
  // got to first: the caller may send it again.
  @Test
  void shouldAnswerAChangeThatLostTheRaceOnItsVersionWithAConflict() {
    // given
    var lost = new OptimisticLockingFailureException("Row was updated or deleted by another transaction");
    var expected = ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("CSW-CUS-0008", "Conflict",
      "The record was changed by another request; try again", new ApiError.Detail(ERROR_DOCS + "/CSW-CUS-0008",
        Map.of())));

    // when
    var actual = handler.changedConcurrently(lost);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
