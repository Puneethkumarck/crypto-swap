package com.cryptoswap.venue.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.test.utility.MvcResponseReader;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

@AutoConfigureMockMvc
public abstract class RestControllerAbstractTest extends FullContextIntegrationTest {

  private static final String ERROR_DOCS_URL = "https://errors.test/venue";
  private static final long MILLIS_TO_WAIT_PAST_AN_ASYNC_TIMEOUT_MOCK_MVC_NEVER_FIRES = 15_000;

  protected final MockMvc mockMvc;

  protected RestControllerAbstractTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
  }

  protected MvcResult perform(RequestBuilder request) throws Exception {
    var mvcResult = mockMvc.perform(request).andReturn();
    if (!mvcResult.getRequest().isAsyncStarted()) {
      return mvcResult;
    }
    mvcResult.getAsyncResult(MILLIS_TO_WAIT_PAST_AN_ASYNC_TIMEOUT_MOCK_MVC_NEVER_FIRES);
    return mockMvc.perform(asyncDispatch(mvcResult)).andReturn();
  }

  protected static ApiError toApiError(MvcResult mvcResult) {
    return MvcResponseReader.read(mvcResult, ApiError.class);
  }

  protected static void assertApiError(MvcResult mvcResult, HttpStatus status, String code, String message) {
    assertApiError(mvcResult, status, code, message, new ApiError.Detail(ERROR_DOCS_URL + "/" + code, Map.of()));
  }

  protected static void assertApiError(MvcResult mvcResult, HttpStatus status, String code, String message,
    ApiError.Detail details) {
    assertThat(mvcResult.getResponse().getStatus()).isEqualTo(status.value());
    assertThat(toApiError(mvcResult)).usingRecursiveComparison()
      .isEqualTo(new ApiError(code, status.getReasonPhrase(), message, details));
  }

  protected static void assertBadRequestApiError(MvcResult mvcResult, String code, String message) {
    assertApiError(mvcResult, HttpStatus.BAD_REQUEST, code, message);
  }

  protected static void assertForbidden(MvcResult mvcResult) {
    assertThat(
      new StatusAndBody(mvcResult.getResponse().getStatus(), mvcResult.getResponse().getContentAsByteArray().length))
      .isEqualTo(new StatusAndBody(HttpStatus.FORBIDDEN.value(), 0));
  }

  private record StatusAndBody(int status, int contentLength) {
  }
}
