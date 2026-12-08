package com.cryptoswap.compliance.domain.review.model.core;

public record RecordedEntry<T>(T entry, boolean created) {

  public static <T> RecordedEntry<T> newlyRecorded(T entry) {
    return new RecordedEntry<>(entry, true);
  }

  public static <T> RecordedEntry<T> onRecord(T entry) {
    return new RecordedEntry<>(entry, false);
  }
}
