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

// Admits an operator on the Ops Console routes by their key (ADR-0025): on a request the matcher
// accepts, an `Authorization: Bearer <key>` whose key matches a configured operator makes that operator
// the request's authentication. Anything else leaves the request unauthenticated, and the
// authorization rules refuse it with the same 401 as a path outside every list. The header is never
// logged. Built inside the security chain, not as a bean, which Spring Boot would also run on every
// request outside the chain.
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
