package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;

// Pins every route admitted without a credential on the application port (ADR-0012, ADR-0017).
// Adding or widening one must change this test. The actuator is admitted only on the management
// port (ADR-0018).
class SecurityConfigurationTest {

  private record AdmittedRoutes(List<String> publicRoutes, List<String> internalRoutes) {
  }

  @Test
  void shouldAdmitOnlyTheInternalRoutes() {
    // given
    var expected = new AdmittedRoutes(List.of(), List.of("/internal/v1/**"));

    // when
    var actual = new AdmittedRoutes(SecurityConfiguration.PUBLIC_ROUTES, SecurityConfiguration.INTERNAL_ROUTES);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMatchARequestOnTheManagementPort() {
    // given
    var environment = environmentWithManagementPort();
    var request = requestOnPort(51001);

    // when
    var actual = new SecurityConfiguration.OnManagementPort(environment).matches(request);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldNotMatchARequestOnAnotherPort() {
    // given
    var environment = environmentWithManagementPort();
    var request = requestOnPort(51000);

    // when
    var actual = new SecurityConfiguration.OnManagementPort(environment).matches(request);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldNotMatchBeforeTheManagementPortIsKnown() {
    // given
    var environment = new MockEnvironment();
    var request = requestOnPort(0);

    // when
    var actual = new SecurityConfiguration.OnManagementPort(environment).matches(request);

    // then
    assertThat(actual).isFalse();
  }

  // The port the server would publish once started; here only an input to the matcher.
  private static MockEnvironment environmentWithManagementPort() {
    return new MockEnvironment().withProperty("local.management.port", "51001"); // fixed-port-ok: nothing binds it
  }

  private static MockHttpServletRequest requestOnPort(int port) {
    var request = new MockHttpServletRequest("GET", "/actuator/health");
    request.setLocalPort(port);
    return request;
  }
}
