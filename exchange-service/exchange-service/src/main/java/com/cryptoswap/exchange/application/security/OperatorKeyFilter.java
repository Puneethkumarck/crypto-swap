package com.cryptoswap.exchange.application.security;

import lombok.RequiredArgsConstructor;
import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class OperatorKeyFilter extends OncePerRequestFilter {

  private static final String BEARER = "Bearer ";

  private final RequestMatcher opsRoutes;
  private final OperatorKeys operatorKeys;
  private final SecurityContextHolderStrategy contexts = SecurityContextHolder.getContextHolderStrategy();

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    throws ServletException, IOException {
    if (opsRoutes.matches(request)) {
      var header = request.getHeader(HttpHeaders.AUTHORIZATION);
      if (header != null && header.startsWith(BEARER) && header.length() > BEARER.length()) {
        operatorKeys.operatorOf(header.substring(BEARER.length())).ifPresent(operator -> {
          var context = contexts.createEmptyContext();
          context.setAuthentication(new OperatorAuthentication(operator));
          contexts.setContext(context);
        });
      }
    }
    chain.doFilter(request, response);
  }
}
