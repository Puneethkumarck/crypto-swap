package com.cryptoswap.custody.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;

// Pins the routes admitted without a credential (ADR-0012, ADR-0017): widening either list
// fails here until this test changes with it. The actuator is in neither list on purpose: it is
// admitted by the port a request arrived on, not by its path (ADR-0018).
class SecurityConfigTest {

  private static final int MANAGEMENT_PORT = 18081;
  private static final int APPLICATION_PORT = 18080;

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

  @Test
  void shouldKeepTheActuatorOutOfBothLists() {
    // when / then
    assertThat(List.of(SecurityConfig.PUBLIC_ROUTES, SecurityConfig.INTERNAL_ROUTES))
      .allSatisfy(routes -> assertThat(routes).noneMatch(route -> route.startsWith("/actuator")));
  }

  @Test
  void shouldTellARequestOnTheManagementPortFromOneOnTheApplicationPort() {
    // given
    var environment = new MockEnvironment()
      .withProperty(SecurityConfig.LOCAL_MANAGEMENT_PORT, String.valueOf(MANAGEMENT_PORT));

    // when
    var answers = List.of(
      SecurityConfig.arrivedOnManagementPort(requestOn(MANAGEMENT_PORT), environment),
      SecurityConfig.arrivedOnManagementPort(requestOn(APPLICATION_PORT), environment));

    // then
    assertThat(answers).containsExactly(true, false);
  }

  @Test
  void shouldAdmitNoRequestBeforeTheManagementPortIsKnown() {
    // when
    var answer = SecurityConfig.arrivedOnManagementPort(requestOn(MANAGEMENT_PORT), new MockEnvironment());

    // then
    assertThat(answer).isFalse();
  }

  private static MockHttpServletRequest requestOn(int port) {
    var request = new MockHttpServletRequest("GET", "/actuator/health");
    request.setLocalPort(port);
    return request;
  }
}
