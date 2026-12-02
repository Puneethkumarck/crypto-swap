package com.cryptoswap.exchange.application.security;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// The roles an endpoint can require. In v1 every operator has the one role (ADR-0025); Guest routes
// require none (ADR-0012).
@NoArgsConstructor(access = PRIVATE)
public final class Roles {

  public static final String OPERATOR = "ROLE_OPERATOR";
}
