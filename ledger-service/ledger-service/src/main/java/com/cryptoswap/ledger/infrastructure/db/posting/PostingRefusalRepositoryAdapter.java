package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import com.cryptoswap.ledger.domain.posting.PostingRefusalRepository;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.infrastructure.db.posting.mapper.PostingRefusalEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

// Joins the transaction of the domain handler that calls it.
@Component
@RequiredArgsConstructor
class PostingRefusalRepositoryAdapter implements PostingRefusalRepository {

  private final PostingRefusalJpaRepository repository;
  private final PostingRefusalEntityMapper mapper;

  @Override
  public PostingRefusal save(PostingRefusal refusal) {
    try {
      return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(refusal)));
    } catch (DuplicateKeyException e) {
      throw new DuplicateReferenceException(refusal.reference(), e);
    }
  }

  @Override
  public Optional<PostingRefusal> findByReference(String reference) {
    return repository.findByReference(reference).map(mapper::toDomain);
  }
}
