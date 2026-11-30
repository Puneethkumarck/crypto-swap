package com.cryptoswap.compliance.application.security;

import com.cryptoswap.compliance.api.model.ApiError;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Set;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class CallerAdmissionFilter extends OncePerRequestFilter {

  public static final String NOT_ADMITTED = "CSW-CMP-0002";

  private static final Set<String> OPEN_PATHS = Set.of("/actuator/health", "/actuator/info");

  private final CallerAdmission callerAdmission;
  private final ObjectMapper objectMapper;

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return OPEN_PATHS.contains(request.getRequestURI());
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    throws ServletException, IOException {
    if (callerAdmission.admits(request)) {
      chain.doFilter(request, response);
      return;
    }
    var status = HttpStatus.UNAUTHORIZED;
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(response.getOutputStream(),
      new ApiError(NOT_ADMITTED, status.name(), "The caller is not admitted", null));
  }
}
