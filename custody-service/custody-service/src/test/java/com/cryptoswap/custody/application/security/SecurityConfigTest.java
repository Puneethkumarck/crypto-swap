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

  private static final int LISTENING_FOR_MANAGEMENT = 18081;
  private static final int LISTENING_FOR_THE_APPLICATION = 18080;

  @Test
  void shouldServeOnlyTheCustodyVendorsWebhookPublicly() {
    // when / then
    assertThat(SecurityConfig.PUBLIC_ROUTES).containsExactly("/webhooks/bitgo/**");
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
      .withProperty(SecurityConfig.LOCAL_MANAGEMENT_PORT, String.valueOf(LISTENING_FOR_MANAGEMENT));

    // when
    var answers = List.of(
      SecurityConfig.arrivedOnManagementPort(requestOn(LISTENING_FOR_MANAGEMENT), environment),
      SecurityConfig.arrivedOnManagementPort(requestOn(LISTENING_FOR_THE_APPLICATION), environment));

    // then
    assertThat(answers).containsExactly(true, false);
  }

  @Test
  void shouldAdmitNoRequestBeforeTheManagementPortIsKnown() {
    // when
    var answer = SecurityConfig.arrivedOnManagementPort(requestOn(LISTENING_FOR_MANAGEMENT), new MockEnvironment());

    // then
    assertThat(answer).isFalse();
  }

  private static MockHttpServletRequest requestOn(int port) {
    var request = new MockHttpServletRequest("GET", "/actuator/health");
    request.setLocalPort(port);
    return request;
  }
}
