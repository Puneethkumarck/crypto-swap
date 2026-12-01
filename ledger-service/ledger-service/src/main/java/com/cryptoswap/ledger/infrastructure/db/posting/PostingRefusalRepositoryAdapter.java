package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import com.cryptoswap.ledger.domain.posting.PostingRefusalRepository;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.infrastructure.db.posting.mapper.PostingRefusalEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

// Joins the transaction of the domain handler that calls it.
@Component
@RequiredArgsConstructor
class PostingRefusalRepositoryAdapter implements PostingRefusalRepository {

  private final PostingRefusalJpaRepository repository;
  private final PostingRefusalEntityMapper mapper;
  private final PostingReferences references;

  @Override
  public PostingRefusal save(PostingRefusal refusal) {
    references.claim(refusal.reference(), refusal.refusedAt());
    try {
      return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(refusal)));
    } catch (DataIntegrityViolationException e) {
      if (UniqueKeys.violated(e, "uk_posting_refusal_reference")) {
        throw DuplicateReferenceException.of(refusal.reference(), e);
      }
      throw e;
    }
  }

  @Override
  public Optional<PostingRefusal> findByReference(String reference) {
    return repository.findByReference(reference).map(mapper::toDomain);
  }
}
