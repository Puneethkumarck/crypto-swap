package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import com.cryptoswap.ledger.domain.posting.PostingRepository;
import com.cryptoswap.ledger.domain.posting.model.core.NetBalance;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingPage;
import com.cryptoswap.ledger.infrastructure.db.posting.mapper.PostingEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

// Joins the transaction of the domain handler that calls it.
@Component
@RequiredArgsConstructor
class PostingRepositoryAdapter implements PostingRepository {

  private static final Sort OLDEST_FIRST = Sort.by("postedAt", "id");

  private final PostingJpaRepository repository;
  private final AccountBalanceViewJpaRepository balanceView;
  private final PostingEntityMapper mapper;
  private final PostingReferences references;

  @Override
  public Posting save(Posting posting) {
    references.claim(posting.reference(), posting.postedAt());
    try {
      return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(posting)));
    } catch (DataIntegrityViolationException e) {
      if (UniqueKeys.violated(e, "uk_posting_reference")) {
        throw DuplicateReferenceException.of(posting.reference(), e);
      }
      throw e;
    }
  }

  @Override
  public Optional<Posting> findByReference(String reference) {
    return repository.findByReference(reference).map(mapper::toDomain);
  }

  @Override
  public PostingPage findByExchangeId(UUID exchangeId, int page, int size) {
    var found = repository.findByExchangeId(exchangeId, PageRequest.of(page, size, OLDEST_FIRST));
    return new PostingPage(found.map(mapper::toDomain).getContent(), page, size, found.getTotalElements());
  }

  @Override
  public List<NetBalance> findNetBalances() {
    return balanceView.findAll().stream().map(mapper::toDomain).toList();
  }
}
