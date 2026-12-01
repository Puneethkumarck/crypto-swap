package com.cryptoswap.compliance.application.controller.record.mapper;

import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import org.mapstruct.Mapper;

@Mapper
public interface ReviewMapper {

  ReviewOutcome toDomain(com.cryptoswap.compliance.api.model.ReviewOutcome outcome);

  ReviewDecisionResponse toResponse(ReviewDecision decision);

  KycDocumentLinkResponse toResponse(KycDocumentLink link);
}
