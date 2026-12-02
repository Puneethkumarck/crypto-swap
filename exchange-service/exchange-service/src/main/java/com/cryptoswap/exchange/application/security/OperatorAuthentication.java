package com.cryptoswap.exchange.application.security;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

// An operator admitted by their key, for one request. It keeps no credential: the key is not needed
// after the match, and must never reach a log.
public final class OperatorAuthentication extends AbstractAuthenticationToken {

  private static final long serialVersionUID = 1L;

  private final Operator operator;

  public OperatorAuthentication(Operator operator) {
    super(List.of(new SimpleGrantedAuthority(Roles.OPERATOR)));
    this.operator = operator;
    setAuthenticated(true);
  }

  @Override
  public Object getCredentials() {
    return "";
  }

  @Override
  public Operator getPrincipal() {
    return operator;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof OperatorAuthentication that && super.equals(that) && operator.equals(that.operator);
  }

  @Override
  public int hashCode() {
    return 31 * super.hashCode() + operator.hashCode();
  }
}
