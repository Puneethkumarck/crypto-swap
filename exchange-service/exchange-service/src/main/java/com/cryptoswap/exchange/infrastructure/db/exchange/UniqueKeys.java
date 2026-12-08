package com.cryptoswap.exchange.infrastructure.db.exchange;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

@NoArgsConstructor(access = PRIVATE)
final class UniqueKeys {

  static boolean violates(DataIntegrityViolationException e, String constraint) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(constraint);
  }
}
