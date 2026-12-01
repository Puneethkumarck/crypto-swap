package com.cryptoswap.ledger.infrastructure.db.posting;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

@NoArgsConstructor(access = PRIVATE)
final class UniqueKeys {

  // Whether the write broke the named unique key. MySQL names it after its table ("posting.uk_posting_reference").
  static boolean violated(DataIntegrityViolationException exception, String key) {
    return exception.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().endsWith(key);
  }
}
