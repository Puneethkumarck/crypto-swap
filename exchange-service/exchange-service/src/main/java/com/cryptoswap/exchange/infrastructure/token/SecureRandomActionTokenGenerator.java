package com.cryptoswap.exchange.infrastructure.token;

import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

@Component
public class SecureRandomActionTokenGenerator implements ActionTokenGenerator {

  private static final int BYTES = 32;

  private final SecureRandom random = new SecureRandom();

  @Override
  public ActionToken next() {
    var bytes = new byte[BYTES];
    random.nextBytes(bytes);
    return new ActionToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
  }
}
