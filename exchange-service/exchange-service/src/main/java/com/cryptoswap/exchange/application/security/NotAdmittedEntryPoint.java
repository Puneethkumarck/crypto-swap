package com.cryptoswap.exchange.application.security;

import com.cryptoswap.exchange.application.controller.ApiErrors;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
@Slf4j
@RequiredArgsConstructor
public class NotAdmittedEntryPoint implements AuthenticationEntryPoint {

  private final ObjectMapper objectMapper;
  private final ApiErrors apiErrors;

  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response,
    @Nullable AuthenticationException exception) throws IOException {
    log.info("Refused a request code={} method={} path={} reason=outside-the-admitted-routes",
      ErrorCodes.NOT_ADMITTED, request.getMethod(), request.getRequestURI());
    var status = HttpStatus.UNAUTHORIZED;
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(response.getOutputStream(),
      apiErrors.of(ErrorCodes.NOT_ADMITTED, status, "The caller is not admitted"));
  }
}
