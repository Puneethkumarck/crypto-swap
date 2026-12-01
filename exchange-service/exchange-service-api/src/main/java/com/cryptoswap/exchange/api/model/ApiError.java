package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import lombok.extern.jackson.Jacksonized;
import java.util.List;
import java.util.Map;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

// The error body of every exchange-service route: `code` is a CSW-EXC-NNNN error code, `status` the
// HTTP reason phrase, and `details` is null when absent.
@Builder
@Jacksonized
public record ApiError(@NotNull String code, @NotNull String status, @NotNull String message,
  @Nullable Detail details) {

  @Builder
  @Jacksonized
  public record Detail(@Nullable String documentLink, Map<String, List<String>> errors) {
  }
}
