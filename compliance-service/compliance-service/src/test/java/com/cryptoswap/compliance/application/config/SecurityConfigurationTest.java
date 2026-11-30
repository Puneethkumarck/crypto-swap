package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

// Pins every route admitted without a credential (ADR-0012, ADR-0017). Adding or widening one
// must change this test.
class SecurityConfigurationTest {

  private record AdmittedRoutes(List<String> publicRoutes, List<String> internalRoutes, List<String> healthRoutes) {
  }

  @Test
  void shouldAdmitOnlyTheInternalRoutesAndHealth() {
    // given
    var expected = new AdmittedRoutes(
      List.of(),
      List.of("/internal/v1/**"),
      List.of("/actuator/health", "/actuator/info"));

    // when
    var actual = new AdmittedRoutes(SecurityConfiguration.PUBLIC_ROUTES, SecurityConfiguration.INTERNAL_ROUTES,
      SecurityConfiguration.HEALTH_ROUTES);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}
