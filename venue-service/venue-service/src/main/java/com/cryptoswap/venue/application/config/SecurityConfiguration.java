package com.cryptoswap.venue.application.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

// ADR-0017: internal routes are admitted by the private network, with no credential. venue-service
// serves no public route (ADR-0012), and every other path, the actuator included, is refused.
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

  static final String INTERNAL_ROUTES = "/internal/v1/**";

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) {
    return http
      .authorizeHttpRequests(requests -> requests
        .requestMatchers(INTERNAL_ROUTES).permitAll()
        .anyRequest().denyAll())
      // No browser and no cookie reach the service, so there is nothing for CSRF to protect.
      .csrf(AbstractHttpConfigurer::disable)
      .httpBasic(AbstractHttpConfigurer::disable)
      .formLogin(AbstractHttpConfigurer::disable)
      .logout(AbstractHttpConfigurer::disable)
      .requestCache(AbstractHttpConfigurer::disable)
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .build();
  }
}
