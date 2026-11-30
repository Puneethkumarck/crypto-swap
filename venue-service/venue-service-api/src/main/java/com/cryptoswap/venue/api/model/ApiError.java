package com.cryptoswap.venue.api.model;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// The error body of every venue-service route; `code` is a CSW-VEN-NNNN error code and `details`
// is null when absent.
public record ApiError(String code, String status, String message, @Nullable Detail details) {

  public record Detail(@Nullable String documentLink, Map<String, List<String>> errors) {
  }
}
