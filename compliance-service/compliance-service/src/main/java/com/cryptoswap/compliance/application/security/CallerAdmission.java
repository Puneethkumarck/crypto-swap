package com.cryptoswap.compliance.application.security;

import jakarta.servlet.http.HttpServletRequest;

// The one seam that decides whether a calling service is admitted. How a service proves who it is
// is not decided yet (ADR-0015); until it is, production admits no caller.
public interface CallerAdmission {

  CallerAdmission NO_CALLER = request -> false;

  boolean admits(HttpServletRequest request);
}
