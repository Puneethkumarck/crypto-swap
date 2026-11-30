package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.application.security.CallerAdmission;
import com.cryptoswap.compliance.application.security.CallerAdmissionFilter;
import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

  // Deny-by-default until an ADR settles how one service is admitted to another (ADR-0015).
  @Bean
  CallerAdmission noCallerAdmitted() {
    return CallerAdmission.NO_CALLER;
  }

  @Bean
  FilterRegistrationBean<CallerAdmissionFilter> callerAdmissionFilter(CallerAdmission callerAdmission,
    ObjectMapper objectMapper) {
    var registration = new FilterRegistrationBean<>(new CallerAdmissionFilter(callerAdmission, objectMapper));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }
}
