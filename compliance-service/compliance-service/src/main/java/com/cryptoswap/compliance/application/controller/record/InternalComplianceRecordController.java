package com.cryptoswap.compliance.application.controller.record;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.application.controller.record.argumentresolver.IdempotencyKeyHeader;
import com.cryptoswap.compliance.application.controller.record.mapper.ComplianceRecordMapper;
import com.cryptoswap.compliance.application.controller.record.mapper.ReviewMapper;
import com.cryptoswap.compliance.domain.review.ReviewService;
import com.cryptoswap.compliance.domain.review.model.core.RecordedEntry;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import java.util.function.Function;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// An Exchange's compliance record, read by the Ops Console through exchange-service, and the operator's review,
// recorded before exchange-service applies it (ADR-0014). Internal routes are admitted by the private network
// (ADR-0017). A review entry is recorded once per Exchange and Idempotency-Key: the request that records it gets
// 201, a retry gets the entry on record with 200.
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
  ResponseEntity<ReviewDecisionResponse> recordReviewDecision(@PathVariable UUID exchangeId,
    @IdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody ReviewDecisionRequest request) {
    return answer(reviewService.recordDecision(exchangeId, idempotencyKey, reviewMapper.toDomain(request.outcome()),
      request.operator()), reviewMapper::toResponse);
  }

  @PostMapping("/{exchangeId}/kyc-documents")
  ResponseEntity<KycDocumentLinkResponse> linkKycDocument(@PathVariable UUID exchangeId,
    @IdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody KycDocumentLinkRequest request) {
    return answer(reviewService.linkKycDocument(exchangeId, idempotencyKey, request.documentReference(),
      request.operator()), reviewMapper::toResponse);
  }

  private static <T, R> ResponseEntity<R> answer(RecordedEntry<T> recorded, Function<T, R> toResponse) {
    return ResponseEntity.status(recorded.created() ? HttpStatus.CREATED : HttpStatus.OK)
      .body(toResponse.apply(recorded.entry()));
  }
}
