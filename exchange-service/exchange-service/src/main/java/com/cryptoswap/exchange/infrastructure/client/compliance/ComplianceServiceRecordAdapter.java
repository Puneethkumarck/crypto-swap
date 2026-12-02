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

// compliance-service's compliance record of one Exchange, for the Ops Console (#36). No answer, a 5xx, or an answer
// that cannot be used (not JSON, or missing a field) is tried up to three times (the Architecture standard's read
// retry), then 503 (ADR-0019). A 4xx, or the record of another Exchange, is a sanitised 500.
@Component
@RequiredArgsConstructor
class ComplianceServiceRecordAdapter implements ComplianceRecordProvider {

  private static final int CLIENT_ERROR = 400;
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
    if (answer == null || answer.exchangeId() == null) {
      throw DependencyUnavailableException.unusableAnswer(ComplianceServiceScreeningAdapter.SERVICE,
        "no record, or a record without its Exchange", null);
    }
    if (!exchangeId.equals(answer.exchangeId())) {
      throw DependencyRefusedException.unusableAnswer(ComplianceServiceScreeningAdapter.SERVICE,
        "the record of another Exchange", null);
    }
    try {
      return mapper.toDomain(answer);
    } catch (NullPointerException | IllegalArgumentException e) {
      throw DependencyUnavailableException.unusableAnswer(ComplianceServiceScreeningAdapter.SERVICE,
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
    if (status < CLIENT_ERROR) {
      return DependencyUnavailableException.unusableAnswer(service,
        "a %d with a body that cannot be read".formatted(status), e);
    }
    return DependencyRefusedException.refused(service, status, e.error().map(ApiError::code).orElse(null), e);
  }
}
