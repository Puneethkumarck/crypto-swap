package com.cryptoswap.custody.test;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.ApiError;
import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
public abstract class RestControllerAbstractTest extends FullContextIntegrationTest {

  protected static final String ERROR_DOCS = "https://docs.crypto-swap.invalid/errors/";

  protected final MockMvc mockMvc;

  protected RestControllerAbstractTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
  }

  protected String json(Object body) {
    return objectMapper.writeValueAsString(body);
  }

  protected <T> T read(MvcResult result, Class<T> type) throws Exception {
    return objectMapper.readValue(result.getResponse().getContentAsString(), type);
  }

  protected void assertApiError(MvcResult result, int status, ApiError expected) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(read(result, ApiError.class)).usingRecursiveComparison().isEqualTo(expected);
  }
}
