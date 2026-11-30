package com.cryptoswap.custody.application.security;

import java.util.List;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

// ADR-0017: other services reach /internal/v1/** through the private network with no
// credential. custody-service serves no public route yet (its vendor webhook comes later), and
// every other route, the actuator included, is refused.
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

  public static final List<String> PUBLIC_ROUTES = List.of();
  public static final List<String> INTERNAL_ROUTES = List.of("/internal/v1/**");

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) {
    return http
      .csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .httpBasic(AbstractHttpConfigurer::disable)
      .formLogin(AbstractHttpConfigurer::disable)
      .logout(AbstractHttpConfigurer::disable)
      .requestCache(AbstractHttpConfigurer::disable)
      .authorizeHttpRequests(requests -> {
        // An error raised by an admitted route is rendered by the error dispatch.
        requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
        PUBLIC_ROUTES.forEach(route -> requests.requestMatchers(route).permitAll());
        INTERNAL_ROUTES.forEach(route -> requests.requestMatchers(route).permitAll());
        requests.anyRequest().denyAll();
      })
      .build();
  }
}
