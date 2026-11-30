package com.cryptoswap.custody.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// Pins the routes admitted without a credential (ADR-0012, ADR-0017): widening either list
// fails here until this test changes with it.
class SecurityConfigTest {

  @Test
  void shouldServeNoPublicRoute() {
    // when / then
    assertThat(SecurityConfig.PUBLIC_ROUTES).isEmpty();
  }

  @Test
  void shouldAdmitOnlyTheVersionOneInternalRoutes() {
    // when / then
    assertThat(SecurityConfig.INTERNAL_ROUTES).containsExactly("/internal/v1/**");
  }
}
