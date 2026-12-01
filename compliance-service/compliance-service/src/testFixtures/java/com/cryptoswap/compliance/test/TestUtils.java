package com.cryptoswap.compliance.test;

import static lombok.AccessLevel.PRIVATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;

import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import org.assertj.core.api.RecursiveComparisonAssert;

@Slf4j
@NoArgsConstructor(access = PRIVATE)
public final class TestUtils {

  public static <T> T argThatIsEqualIgnoringTimestamps(T expected) {
    return argThatIsEqualIgnoringTimestampsAnd(expected);
  }

  public static <T> T argThatIsEqualIgnoringTimestampsAnd(T expected, String... fieldsToIgnore) {
    return argThat(it -> isEqualIgnoringTimestampsAnd(it, expected, fieldsToIgnore));
  }

  // For a handler that stamps the time itself from an injected Clock: the time is compared too, and only the given
  // fields, such as generated ids, are left out.
  public static <T> T argThatIsEqualIgnoring(T expected, String... fieldsToIgnore) {
    return argThat(it -> isEqualIgnoring(it, expected, fieldsToIgnore));
  }

  public static <T> boolean isEqualIgnoring(T original, T expected, String... fieldsToIgnore) {
    try {
      assertThat(original).usingRecursiveComparison().ignoringFields(fieldsToIgnore).isEqualTo(expected);
      return true;
    } catch (Throwable t) { // assertion failures extend Error
      log.error("Comparison failed %s".formatted(t.toString()));
      return false;
    }
  }

  public static <T> boolean isEqualIgnoringTimestamps(T original, T expected) {
    return isEqualIgnoringTimestampsAnd(original, expected);
  }

  public static <T> boolean isEqualIgnoringTimestampsAnd(T original, T expected, String... fieldsToIgnore) {
    try {
      ignoringTimestampsAnd(original, fieldsToIgnore).isEqualTo(expected);
      return true;
    } catch (Throwable t) { // assertion failures extend Error
      log.error("Comparison failed %s".formatted(t.toString()));
      return false;
    }
  }

  private static <T> RecursiveComparisonAssert<?> ignoringTimestampsAnd(T original, String... fieldsToIgnore) {
    return assertThat(original)
      .usingRecursiveComparison()
      .ignoringFieldsOfTypes(ZonedDateTime.class)
      .ignoringFieldsOfTypes(LocalDateTime.class)
      .ignoringFieldsOfTypes(LocalDate.class)
      .ignoringFieldsOfTypes(Instant.class)
      .ignoringFields(fieldsToIgnore);
  }
}
