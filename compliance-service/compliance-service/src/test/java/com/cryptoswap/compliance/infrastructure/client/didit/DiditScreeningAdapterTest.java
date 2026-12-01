package com.cryptoswap.compliance.infrastructure.client.didit;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.cryptoswap.compliance.application.config.DiditProperties;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DiditScreeningAdapterTest {

  private static final String URL = "https://didit.test";

  private final DiditFeignClient didit = mock(DiditFeignClient.class);

  @ParameterizedTest
  @ValueSource(strings = {"UNKNOWN", "LOW", "MEDIUM", "HIGH", "CRITICAL"})
  void shouldAcceptASeverityDiditLists(String severity) {
    // when / then
    assertThatNoException().isThrownBy(() -> new DiditScreeningAdapter(didit,
      new DiditProperties(URL, Set.of(severity))));
  }

  // A severity the adapter never sees from Didit would let HIGH and CRITICAL through as clear.
  @ParameterizedTest
  @ValueSource(strings = {"CRITCAL", "critical", "high", ""})
  void shouldRefuseToStartWithASeverityDiditDoesNotList(String severity) {
    // when / then
    assertThatThrownBy(() -> new DiditScreeningAdapter(didit, new DiditProperties(URL, Set.of(severity))))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.clients.didit.flagged-severities must name one or more of "
        + "[UNKNOWN, LOW, MEDIUM, HIGH, CRITICAL], not [%s]".formatted(severity));
  }

  @Test
  void shouldRefuseToStartWithNoFlaggedSeverity() {
    // when / then
    assertThatThrownBy(() -> new DiditScreeningAdapter(didit, new DiditProperties(URL, Set.of())))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("application.clients.didit.flagged-severities must name one or more of "
        + "[UNKNOWN, LOW, MEDIUM, HIGH, CRITICAL], not []");
  }
}
