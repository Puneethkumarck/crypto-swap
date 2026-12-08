package com.cryptoswap.compliance.test;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.test.utility.MvcResponseReader;
import tools.jackson.databind.ObjectMapper;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
public abstract class RestControllerAbstractTest extends FullContextIntegrationTest {

  public static final String ERROR_DOCS_URL = "https://errors.test/compliance";

  protected final MockMvc mockMvc;
  protected final MvcResponseReader responseReader;

  protected RestControllerAbstractTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
    this.responseReader = new MvcResponseReader(objectMapper);
  }

  protected static ApiError apiError(HttpStatus status, String code, String message) {
    return apiError(status, code, message, Map.of());
  }

  protected static ApiError apiError(HttpStatus status, String code, String message,
    Map<String, List<String>> errors) {
    return new ApiError(code, status.name(), message, new ApiError.Detail(ERROR_DOCS_URL + "/" + code, errors));
  }

  protected void assertApiError(MvcResult result, HttpStatus status, String code, String message)
    throws UnsupportedEncodingException {
    assertApiError(result, status, code, message, Map.of());
  }

  protected void assertApiError(MvcResult result, HttpStatus status, String code, String message,
    Map<String, List<String>> errors) throws UnsupportedEncodingException {
    assertThat(new StatusAndError(result.getResponse().getStatus(), responseReader.read(result, ApiError.class)))
      .usingRecursiveComparison()
      .isEqualTo(new StatusAndError(status.value(), apiError(status, code, message, errors)));
  }

  protected void assertBadRequestApiError(MvcResult result, String code, String message)
    throws UnsupportedEncodingException {
    assertApiError(result, HttpStatus.BAD_REQUEST, code, message);
  }

  private record StatusAndError(int status, ApiError error) {
  }
}
