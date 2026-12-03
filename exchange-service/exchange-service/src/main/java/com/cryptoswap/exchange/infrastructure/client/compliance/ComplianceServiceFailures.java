package com.cryptoswap.exchange.infrastructure.client.compliance;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;

// A failed call to compliance-service, as ADR-0019 classes it, for every adapter over compliance-service-client: no
// answer (a body that broke off after the headers included), a 5xx, or a 2xx or 3xx whose body cannot be read is
// compliance-service unavailable, which the caller retries and then answers 503; a 4xx is our bug, a sanitised 500.
final class ComplianceServiceFailures {

  static final String SERVICE = "compliance-service";
  private static final int CLIENT_ERROR = 400;
  private static final int SERVER_ERROR = 500;

  private ComplianceServiceFailures() {
  }

  static RuntimeException translate(ComplianceServiceException e) {
    if (BrokenOffAnswers.brokenOff(e)) {
      return DependencyUnavailableException.of(SERVICE, 0, e);
    }
    var status = e.httpStatus();
    if (status <= 0 || status >= SERVER_ERROR) {
      return DependencyUnavailableException.of(SERVICE, status, e);
    }
    if (status < CLIENT_ERROR) {
      return DependencyUnavailableException.unusableAnswer(SERVICE,
        "a %d with a body that cannot be read".formatted(status), e);
    }
    return DependencyRefusedException.refused(SERVICE, status, e.error().map(ApiError::code).orElse(null), e);
  }
}
