package com.cryptoswap.compliance.domain.review.model.core;

// A review entry as the service answers it: created by this request, or already on record under its key (a replay,
// or a concurrent request that won the key). The controller answers 201 for the first and 200 for the second.
public record RecordedEntry<T>(T entry, boolean created) {

  public static <T> RecordedEntry<T> newlyRecorded(T entry) {
    return new RecordedEntry<>(entry, true);
  }

  public static <T> RecordedEntry<T> onRecord(T entry) {
    return new RecordedEntry<>(entry, false);
  }
}
