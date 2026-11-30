package com.cryptoswap.custody.api.model;

import java.util.List;
import java.util.Map;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

public record ApiError(
  @NotNull String code,
  @NotNull String status,
  @NotNull String message,
  @Nullable Detail details) {

  public record Detail(String documentLink, Map<String, List<String>> errors) {
  }
}
