package com.cryptoswap.exchange.infrastructure.client.compliance;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ComplianceRecordProvider;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import com.cryptoswap.exchange.infrastructure.client.compliance.mapper.ComplianceRecordMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// compliance-service's compliance record of one Exchange, for the Ops Console (#36). Failures are classified as
// for the screening at creation (ComplianceServiceScreeningAdapter): no answer or a 5xx is tried up to three times
// (the Architecture standard's read retry), then 503; a 4xx, or a record of another Exchange or missing a field, is
// a sanitised 500 (ADR-0019).
@Component
@RequiredArgsConstructor
class ComplianceServiceRecordAdapter implements ComplianceRecordProvider {

  private static final int SERVER_ERROR = 500;

  private final ComplianceServiceClient complianceServiceClient;
  private final ComplianceRecordMapper mapper;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public ComplianceRecord complianceRecordOf(UUID exchangeId) {
    ComplianceRecordResponse answer;
    try {
      answer = complianceServiceClient.getComplianceRecord(exchangeId);
    } catch (ComplianceServiceException e) {
      throw translate(e);
    }
    if (answer == null || !exchangeId.equals(answer.exchangeId())) {
      throw DependencyRefusedException.unusableAnswer(ComplianceServiceScreeningAdapter.SERVICE,
        "no record, or the record of another Exchange", null);
    }
    try {
      return mapper.toDomain(answer);
    } catch (NullPointerException | IllegalArgumentException e) {
      throw DependencyRefusedException.unusableAnswer(ComplianceServiceScreeningAdapter.SERVICE,
        "a record missing a field or with a bad amount", e);
    }
  }

  private static RuntimeException translate(ComplianceServiceException e) {
    var service = ComplianceServiceScreeningAdapter.SERVICE;
    if (BrokenOffAnswers.brokenOff(e)) {
      return DependencyUnavailableException.of(service, 0, e);
    }
    var status = e.httpStatus();
    if (status <= 0 || status >= SERVER_ERROR) {
      return DependencyUnavailableException.of(service, status, e);
    }
    return DependencyRefusedException.refused(service, status, e.error().map(ApiError::code).orElse(null), e);
  }
}
