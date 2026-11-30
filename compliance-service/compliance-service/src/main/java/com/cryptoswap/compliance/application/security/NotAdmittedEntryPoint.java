package com.cryptoswap.compliance.application.security;

import com.cryptoswap.compliance.api.model.ApiError;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

// Answers a path outside the admitted routes. It writes the body itself: an /error dispatch would
// be refused as well.
@RequiredArgsConstructor
public class NotAdmittedEntryPoint implements AuthenticationEntryPoint {

  public static final String NOT_ADMITTED = "CSW-CMP-0002";

  private final ObjectMapper objectMapper;

  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response,
    @Nullable AuthenticationException exception) throws IOException {
    var status = HttpStatus.UNAUTHORIZED;
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(response.getOutputStream(),
      new ApiError(NOT_ADMITTED, status.name(), "The caller is not admitted", null));
  }
}
