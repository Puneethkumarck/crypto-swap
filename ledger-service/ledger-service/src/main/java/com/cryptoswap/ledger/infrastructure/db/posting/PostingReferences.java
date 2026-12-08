package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PostingReferences {

  private final PostingReferenceJpaRepository repository;

  void claim(String reference, Instant handledAt) {
    if (repository.existsById(reference)) {
      throw DuplicateReferenceException.of(reference, new IllegalStateException("reference already claimed"));
    }
    try {
      repository.saveAndFlush(new PostingReferenceEntity(reference, handledAt));
    } catch (DataIntegrityViolationException e) {
      throw DuplicateReferenceException.of(reference, e);
    }
  }
}
