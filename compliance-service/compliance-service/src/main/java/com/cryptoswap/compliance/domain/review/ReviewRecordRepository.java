package com.cryptoswap.compliance.domain.review;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRecordRepository {

  // Throws DuplicateIdempotencyKeyException when a decision is already on record under its Exchange and key.
  ReviewDecision saveDecision(ReviewDecision decision) throws DuplicateIdempotencyKeyException;

  Optional<ReviewDecision> findDecision(UUID exchangeId, String idempotencyKey);

  // Oldest first.
  List<ReviewDecision> findDecisionsByExchangeId(UUID exchangeId);

  // Throws DuplicateIdempotencyKeyException when a link is already on record under its Exchange and key.
  KycDocumentLink saveKycDocument(KycDocumentLink link) throws DuplicateIdempotencyKeyException;

  Optional<KycDocumentLink> findKycDocument(UUID exchangeId, String idempotencyKey);

  // Oldest first.
  List<KycDocumentLink> findKycDocumentsByExchangeId(UUID exchangeId);
}
