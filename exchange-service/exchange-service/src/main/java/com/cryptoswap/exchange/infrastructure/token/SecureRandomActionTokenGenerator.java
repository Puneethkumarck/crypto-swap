package com.cryptoswap.exchange.infrastructure.token;

import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

// 32 bytes from the platform's secure random source, as unpadded base64url: the shape of the action secret the
// website makes (ADR-0009, ADR-0012), so the website reads an emailed link as it reads the private link.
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
