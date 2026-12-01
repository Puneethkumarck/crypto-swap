package com.cryptoswap.compliance.test.utility;

import tools.jackson.databind.ObjectMapper;
import java.io.UnsupportedEncodingException;
import org.springframework.test.web.servlet.MvcResult;

// Reads a MockMvc response body as the given type.
public class MvcResponseReader {

  private final ObjectMapper objectMapper;

  public MvcResponseReader(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public <T> T read(MvcResult result, Class<T> type) throws UnsupportedEncodingException {
    return objectMapper.readValue(result.getResponse().getContentAsString(), type);
  }
}
