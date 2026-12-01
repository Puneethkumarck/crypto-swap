package com.cryptoswap.compliance.infrastructure.db.review;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.review.ReviewRecordRepository;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.infrastructure.db.review.mapper.ReviewEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

// Joins the transaction of the domain handler that calls it.
@Component
@RequiredArgsConstructor
class ReviewRecordRepositoryAdapter implements ReviewRecordRepository {

  // The unique keys on (exchange_id, idempotency_key) (V3__37); MySQL names them in a duplicate-entry error.
  static final String DECISION_KEY = "uk_review_decision_exchange_key";
  static final String KYC_DOCUMENT_KEY = "uk_kyc_document_exchange_key";

  private final ReviewDecisionJpaRepository decisionRepository;
  private final KycDocumentJpaRepository kycDocumentRepository;
  private final ReviewEntityMapper mapper;

  // Flushed at once, so a concurrent request under the same key fails here on the unique key. Only a breach of that
  // key is a duplicate; any other integrity failure is rethrown.
  @Override
  public ReviewDecision saveDecision(ReviewDecision decision) {
    return saveOnce(DECISION_KEY, decision.exchangeId(), decision.idempotencyKey(),
      () -> mapper.toDomain(decisionRepository.saveAndFlush(mapper.toEntity(decision))));
  }

  @Override
  public Optional<ReviewDecision> findDecision(UUID exchangeId, String idempotencyKey) {
    return decisionRepository.findByExchangeIdAndIdempotencyKey(exchangeId, idempotencyKey).map(mapper::toDomain);
  }

  @Override
  public List<ReviewDecision> findDecisionsByExchangeId(UUID exchangeId) {
    return decisionRepository.findByExchangeIdOrderByDecidedAtAscIdAsc(exchangeId).stream()
      .map(mapper::toDomain)
      .toList();
  }

  @Override
  public KycDocumentLink saveKycDocument(KycDocumentLink link) {
    return saveOnce(KYC_DOCUMENT_KEY, link.exchangeId(), link.idempotencyKey(),
      () -> mapper.toDomain(kycDocumentRepository.saveAndFlush(mapper.toEntity(link))));
  }

  @Override
  public Optional<KycDocumentLink> findKycDocument(UUID exchangeId, String idempotencyKey) {
    return kycDocumentRepository.findByExchangeIdAndIdempotencyKey(exchangeId, idempotencyKey)
      .map(mapper::toDomain);
  }

  @Override
  public List<KycDocumentLink> findKycDocumentsByExchangeId(UUID exchangeId) {
    return kycDocumentRepository.findByExchangeIdOrderByLinkedAtAscIdAsc(exchangeId).stream()
      .map(mapper::toDomain)
      .toList();
  }

  private static <T> T saveOnce(String uniqueKey, UUID exchangeId, String idempotencyKey, Supplier<T> save) {
    try {
      return save.get();
    } catch (DataIntegrityViolationException e) {
      if (String.valueOf(e.getMostSpecificCause().getMessage()).contains(uniqueKey)) {
        throw DuplicateIdempotencyKeyException.onRecord(exchangeId, idempotencyKey, e);
      }
      throw e;
    }
  }
}
