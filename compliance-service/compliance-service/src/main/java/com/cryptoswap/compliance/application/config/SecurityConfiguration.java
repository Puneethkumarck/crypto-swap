package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.application.controller.ApiErrors;
import com.cryptoswap.compliance.application.security.NotAdmittedEntryPoint;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.stream.Stream;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

// The routes admitted without a credential; every other path is refused (ADR-0012, ADR-0017).
// Internal routes are admitted by the private network, not by the application. The actuator is
// admitted only on its own management port (ADR-0018); on the application port it is refused.
// Spring Boot applies this chain to both ports.
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

  // compliance-service serves no route of ADR-0012.
  static final List<String> PUBLIC_ROUTES = List.of();
  static final List<String> INTERNAL_ROUTES = List.of("/internal/v1/**");

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper, ApiErrors apiErrors,
    Environment environment) throws Exception {
    var notAdmitted = new NotAdmittedEntryPoint(objectMapper, apiErrors);
    var admitted = Stream.of(PUBLIC_ROUTES, INTERNAL_ROUTES).flatMap(List::stream).toArray(String[]::new);
    var actuatorOnManagementPort = new AndRequestMatcher(new OnManagementPort(environment),
      EndpointRequest.toAnyEndpoint());
    return http
      .authorizeHttpRequests(requests -> requests
        .requestMatchers(actuatorOnManagementPort).permitAll()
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

  // A request that arrived on the management port. The port is read per request, because the
  // server publishes it (local.management.port) only once it has started, and a test runs it on
  // a port chosen at start-up.
  record OnManagementPort(Environment environment) implements RequestMatcher {

    @Override
    public boolean matches(HttpServletRequest request) {
      var managementPort = environment.getProperty("local.management.port", Integer.class);
      return managementPort != null && managementPort == request.getLocalPort();
    }
  }
}
