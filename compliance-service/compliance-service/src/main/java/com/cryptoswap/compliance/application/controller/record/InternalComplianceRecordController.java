package com.cryptoswap.compliance.application.controller.record;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.IdempotencyKey;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.application.controller.record.mapper.ComplianceRecordMapper;
import com.cryptoswap.compliance.application.controller.record.mapper.ReviewMapper;
import com.cryptoswap.compliance.domain.review.ReviewService;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// An Exchange's compliance record, read by the Ops Console through exchange-service, and the operator's review,
// recorded before exchange-service applies it (ADR-0014). Internal routes are admitted by the private network
// (ADR-0017). A review entry is recorded once per Exchange and Idempotency-Key; a retry gets the entry on record
// with 200.
@RestController
@RequestMapping("/internal/v1/compliance-records")
@RequiredArgsConstructor
class InternalComplianceRecordController {

  private final ComplianceRecordQueryHandler queryHandler;
  private final ComplianceRecordMapper mapper;
  private final ReviewService reviewService;
  private final ReviewMapper reviewMapper;

  @GetMapping("/{exchangeId}")
  ComplianceRecordResponse getComplianceRecord(@PathVariable UUID exchangeId) {
    return mapper.toResponse(queryHandler.find(exchangeId));
  }

  @PostMapping("/{exchangeId}/review-decisions")
  ReviewDecisionResponse recordReviewDecision(@PathVariable UUID exchangeId,
    @RequestHeader(IdempotencyKey.HEADER) @Pattern(regexp = IdempotencyKey.PATTERN, message = IdempotencyKey.MESSAGE) String idempotencyKey,
    @Valid @RequestBody ReviewDecisionRequest request) {
    return reviewMapper.toResponse(reviewService.recordDecision(exchangeId, idempotencyKey,
      reviewMapper.toDomain(request.outcome()), request.operator()));
  }

  @PostMapping("/{exchangeId}/kyc-documents")
  KycDocumentLinkResponse linkKycDocument(@PathVariable UUID exchangeId,
    @RequestHeader(IdempotencyKey.HEADER) @Pattern(regexp = IdempotencyKey.PATTERN, message = IdempotencyKey.MESSAGE) String idempotencyKey,
    @Valid @RequestBody KycDocumentLinkRequest request) {
    return reviewMapper.toResponse(reviewService.linkKycDocument(exchangeId, idempotencyKey,
      request.documentReference(), request.operator()));
  }
}
