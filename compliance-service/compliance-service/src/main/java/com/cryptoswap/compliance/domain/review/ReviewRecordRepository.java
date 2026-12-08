package com.cryptoswap.compliance.domain.review;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRecordRepository {

  ReviewDecision saveDecision(ReviewDecision decision) throws DuplicateIdempotencyKeyException;

  Optional<ReviewDecision> findDecision(UUID exchangeId, String idempotencyKey);

  List<ReviewDecision> findDecisionsByExchangeId(UUID exchangeId);

  KycDocumentLink saveKycDocument(KycDocumentLink link) throws DuplicateIdempotencyKeyException;

  Optional<KycDocumentLink> findKycDocument(UUID exchangeId, String idempotencyKey);

  List<KycDocumentLink> findKycDocumentsByExchangeId(UUID exchangeId);
}
