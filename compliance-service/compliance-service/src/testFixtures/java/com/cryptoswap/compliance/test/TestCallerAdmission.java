package com.cryptoswap.compliance.test;

import com.cryptoswap.compliance.application.security.CallerAdmission;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

// Stands in for the admission mechanism until an ADR chooses one (ADR-0015): a test admits a
// request by sending this header. Production admits no caller.
@TestConfiguration(proxyBeanMethods = false)
public class TestCallerAdmission {

  public static final String HEADER = "X-Test-Caller";
  public static final String ADMITTED = "admitted";

  @Bean
  @Primary
  CallerAdmission testCallerAdmission() {
    return request -> ADMITTED.equals(request.getHeader(HEADER));
  }
}
