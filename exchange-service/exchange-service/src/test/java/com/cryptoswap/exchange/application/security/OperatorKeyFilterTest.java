package com.cryptoswap.exchange.application.security;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.UNKNOWN_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.application.config.OpsProperties;
import java.util.List;
import jakarta.servlet.FilterChain;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

class OperatorKeyFilterTest {

  private final OperatorKeyFilter filter = new OperatorKeyFilter(
    PathPatternRequestMatcher.withDefaults().matcher("/ops/v1/**"),
    new OperatorKeys(new OpsProperties(List.of(ALICE + ":" + ALICE_KEY_HASH))));

  // What the rest of the chain saw, and that it ran.
  private @Nullable Authentication seen;
  private boolean passedOn;
  private final FilterChain chain = (request, response) -> {
    passedOn = true;
    seen = SecurityContextHolder.getContext().getAuthentication();
  };

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void shouldAuthenticateTheOperatorOfAValidKeyOnAnOpsRoute() throws Exception {
    // given
    var request = request("/ops/v1/creation-pauses", bearer(ALICE_KEY));

    // when
    filter.doFilter(request, new MockHttpServletResponse(), chain);

    // then
    assertThat(new Outcome(passedOn, seen)).usingRecursiveComparison()
      .isEqualTo(new Outcome(true, new OperatorAuthentication(new Operator(ALICE))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Bearer " + UNKNOWN_KEY, "Bearer ", "Bearer", ALICE_KEY, "bearer " + ALICE_KEY,
    "Basic b3BzLWFsaWNlOnNlY3JldA==", "Bearer  " + ALICE_KEY, ""})
  void shouldLeaveAnyOtherHeaderUnauthenticated(String header) throws Exception {
    // given
    var request = request("/ops/v1/creation-pauses", header);

    // when
    filter.doFilter(request, new MockHttpServletResponse(), chain);

    // then
    assertThat(new Outcome(passedOn, seen)).usingRecursiveComparison().isEqualTo(new Outcome(true, null));
  }

  @Test
  void shouldLeaveARequestWithoutAHeaderUnauthenticated() throws Exception {
    // given
    var request = new MockHttpServletRequest("GET", "/ops/v1/creation-pauses");

    // when
    filter.doFilter(request, new MockHttpServletResponse(), chain);

    // then
    assertThat(new Outcome(passedOn, seen)).usingRecursiveComparison().isEqualTo(new Outcome(true, null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/guest/assets", "/internal/v1/quotes", "/ops/v2/creation-pauses", "/ops/creation-pauses",
    "/actuator/health", "/"})
  void shouldIgnoreAValidKeyOutsideTheOpsRoutes(String path) throws Exception {
    // given
    var request = request(path, bearer(ALICE_KEY));

    // when
    filter.doFilter(request, new MockHttpServletResponse(), chain);

    // then
    assertThat(new Outcome(passedOn, seen)).usingRecursiveComparison().isEqualTo(new Outcome(true, null));
  }

  private static MockHttpServletRequest request(String path, String authorization) {
    var request = new MockHttpServletRequest("GET", path);
    request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
    return request;
  }

  private record Outcome(boolean passedOn, @Nullable Authentication authentication) {
  }
}
