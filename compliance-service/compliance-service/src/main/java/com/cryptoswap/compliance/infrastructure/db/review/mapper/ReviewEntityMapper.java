package com.cryptoswap.compliance.infrastructure.db.review.mapper;

import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.infrastructure.db.review.KycDocumentEntity;
import com.cryptoswap.compliance.infrastructure.db.review.ReviewDecisionEntity;
import org.mapstruct.Mapper;

@Mapper
public interface ReviewEntityMapper {

  ReviewDecisionEntity toEntity(ReviewDecision decision);

  ReviewDecision toDomain(ReviewDecisionEntity entity);

  KycDocumentEntity toEntity(KycDocumentLink link);

  KycDocumentLink toDomain(KycDocumentEntity entity);
}
