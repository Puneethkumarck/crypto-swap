package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.application.controller.ApiErrors;
import com.cryptoswap.compliance.application.security.NotAdmittedEntryPoint;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

// The routes admitted without a credential; every other path is refused (ADR-0012, ADR-0017).
// Internal routes are admitted by the private network, not by the application.
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

  // compliance-service serves no route of ADR-0012.
  static final List<String> PUBLIC_ROUTES = List.of();
  static final List<String> INTERNAL_ROUTES = List.of("/internal/v1/**");
  // The health and info endpoints, exact paths only: health groups and every other actuator path stay closed.
  static final List<String> HEALTH_ROUTES = List.of("/actuator/health", "/actuator/info");

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper, ApiErrors apiErrors)
    throws Exception {
    var notAdmitted = new NotAdmittedEntryPoint(objectMapper, apiErrors);
    var admitted = Stream.of(PUBLIC_ROUTES, INTERNAL_ROUTES, HEALTH_ROUTES).flatMap(List::stream)
      .toArray(String[]::new);
    return http
      .authorizeHttpRequests(requests -> requests
        .requestMatchers(admitted).permitAll()
        .anyRequest().denyAll())
      // No browser and no cookie reach the service, so there is no cross-site request to forge.
      .csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .formLogin(AbstractHttpConfigurer::disable)
      .httpBasic(AbstractHttpConfigurer::disable)
      .logout(AbstractHttpConfigurer::disable)
      .requestCache(AbstractHttpConfigurer::disable)
      .exceptionHandling(exceptions -> exceptions
        .authenticationEntryPoint(notAdmitted)
        .accessDeniedHandler((request, response, denied) -> notAdmitted.commence(request, response, null)))
      .build();
  }
}
