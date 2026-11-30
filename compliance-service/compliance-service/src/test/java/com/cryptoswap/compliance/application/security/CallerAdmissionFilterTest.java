package com.cryptoswap.compliance.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ApiError;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CallerAdmissionFilterTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private record Outcome(int status, boolean passedOn, String body) {
  }

  @Test
  void shouldRefuseEveryCallerByDefault() throws Exception {
    // given
    var filter = new CallerAdmissionFilter(CallerAdmission.NO_CALLER, JSON);
    var request = new MockHttpServletRequest("POST", "/v1/screenings/recipient-address");
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();
    var expected = new Outcome(401, false, JSON.writeValueAsString(
      new ApiError("CSW-CMP-0002", "UNAUTHORIZED", "The caller is not admitted", null)));

    // when
    filter.doFilter(request, response, chain);

    // then
    assertThat(new Outcome(response.getStatus(), chain.getRequest() != null, response.getContentAsString()))
      .usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/info"})
  void shouldLeaveHealthAndInfoOpen(String path) throws Exception {
    // given
    var filter = new CallerAdmissionFilter(CallerAdmission.NO_CALLER, JSON);
    var request = new MockHttpServletRequest("GET", path);
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();

    // when
    filter.doFilter(request, response, chain);

    // then
    assertThat(new Outcome(response.getStatus(), chain.getRequest() != null, response.getContentAsString()))
      .usingRecursiveComparison().isEqualTo(new Outcome(200, true, ""));
  }

  @Test
  void shouldPassOnAnAdmittedCaller() throws Exception {
    // given
    var filter = new CallerAdmissionFilter(request -> true, JSON);
    var request = new MockHttpServletRequest("POST", "/v1/screenings/recipient-address");
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();

    // when
    filter.doFilter(request, response, chain);

    // then
    assertThat(new Outcome(response.getStatus(), chain.getRequest() != null, response.getContentAsString()))
      .usingRecursiveComparison().isEqualTo(new Outcome(200, true, ""));
  }
}
