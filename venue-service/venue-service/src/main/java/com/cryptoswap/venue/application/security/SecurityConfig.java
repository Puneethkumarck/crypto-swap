package com.cryptoswap.venue.application.security;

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

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

  static final String INTERNAL_ROUTES = "/internal/v1/**";
  private static final String MANAGEMENT_PORT = "local.management.port";

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment) {
    var actuatorOnManagementPort = new AndRequestMatcher(EndpointRequest.toAnyEndpoint(),
      onManagementPort(environment));
    return http
      .authorizeHttpRequests(requests -> requests
        .requestMatchers(actuatorOnManagementPort).permitAll()
        .requestMatchers(INTERNAL_ROUTES).permitAll()
        .anyRequest().denyAll())
      .csrf(AbstractHttpConfigurer::disable)
      .httpBasic(AbstractHttpConfigurer::disable)
      .formLogin(AbstractHttpConfigurer::disable)
      .logout(AbstractHttpConfigurer::disable)
      .requestCache(AbstractHttpConfigurer::disable)
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .build();
  }

  private static RequestMatcher onManagementPort(Environment environment) {
    return (HttpServletRequest request) -> {
      var port = environment.getProperty(MANAGEMENT_PORT, Integer.class);
      return port != null && port == request.getLocalPort();
    };
  }
}
