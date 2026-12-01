package com.cryptoswap.venue.test.utility;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.test.web.servlet.MvcResult;

@NoArgsConstructor(access = PRIVATE)
public final class MvcResponseReader {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  public static <T> T read(MvcResult mvcResult, Class<T> type) {
    return JSON.readValue(mvcResult.getResponse().getContentAsByteArray(), type);
  }
}
