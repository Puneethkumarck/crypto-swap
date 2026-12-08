package com.cryptoswap.custody.application.security;

import java.util.List;
import jakarta.servlet.DispatcherType;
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

  public static final List<String> PUBLIC_ROUTES = List.of("/webhooks/bitgo/**");
  public static final List<String> INTERNAL_ROUTES = List.of("/internal/v1/**");

  static final String LOCAL_MANAGEMENT_PORT = "local.management.port";

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment) {
    return http
      .csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .httpBasic(AbstractHttpConfigurer::disable)
      .formLogin(AbstractHttpConfigurer::disable)
      .logout(AbstractHttpConfigurer::disable)
      .requestCache(AbstractHttpConfigurer::disable)
      .authorizeHttpRequests(requests -> {
        requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
        requests.requestMatchers(actuatorOnManagementPort(environment)).permitAll();
        PUBLIC_ROUTES.forEach(route -> requests.requestMatchers(route).permitAll());
        INTERNAL_ROUTES.forEach(route -> requests.requestMatchers(route).permitAll());
        requests.anyRequest().denyAll();
      })
      .build();
  }

  static RequestMatcher actuatorOnManagementPort(Environment environment) {
    return new AndRequestMatcher(request -> arrivedOnManagementPort(request, environment),
      EndpointRequest.toAnyEndpoint());
  }

  static boolean arrivedOnManagementPort(HttpServletRequest request, Environment environment) {
    var managementPort = environment.getProperty(LOCAL_MANAGEMENT_PORT, Integer.class);
    return managementPort != null && managementPort == request.getLocalPort();
  }
}
