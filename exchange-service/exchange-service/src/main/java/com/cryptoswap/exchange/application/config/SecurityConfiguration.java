package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.application.controller.ApiErrors;
import com.cryptoswap.exchange.application.security.NotAdmittedEntryPoint;
import com.cryptoswap.exchange.application.security.OperatorKeyFilter;
import com.cryptoswap.exchange.application.security.OperatorKeys;
import com.cryptoswap.exchange.application.security.Roles;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.stream.Stream;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfiguration {

  static final List<String> PUBLIC_ROUTES = List.of("/v1/guest/**");
  static final List<String> INTERNAL_ROUTES = List.of("/internal/v1/**");
  static final List<String> OPS_ROUTES = List.of("/ops/v1/**");

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper, ApiErrors apiErrors,
    Environment environment, OperatorKeys operatorKeys) throws Exception {
    var notAdmitted = new NotAdmittedEntryPoint(objectMapper, apiErrors);
    var admitted = Stream.of(PUBLIC_ROUTES, INTERNAL_ROUTES).flatMap(List::stream).toArray(String[]::new);
    var ops = OPS_ROUTES.toArray(String[]::new);
    var opsRoutes = new OrRequestMatcher(OPS_ROUTES.stream()
      .<RequestMatcher>map(PathPatternRequestMatcher.withDefaults()::matcher).toList());
    var actuatorOnManagementPort = new AndRequestMatcher(new OnManagementPort(environment),
      EndpointRequest.toAnyEndpoint());
    return http
      .addFilterBefore(new OperatorKeyFilter(opsRoutes, operatorKeys), AuthorizationFilter.class)
      .authorizeHttpRequests(requests -> requests
        .requestMatchers(actuatorOnManagementPort).permitAll()
        .requestMatchers(admitted).permitAll()
        .requestMatchers(ops).hasAuthority(Roles.OPERATOR)
        .anyRequest().denyAll())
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

  record OnManagementPort(Environment environment) implements RequestMatcher {

    @Override
    public boolean matches(HttpServletRequest request) {
      var managementPort = environment.getProperty("local.management.port", Integer.class);
      return managementPort != null && managementPort == request.getLocalPort();
    }
  }
}
