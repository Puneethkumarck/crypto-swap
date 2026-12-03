package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.infrastructure.client.compliance.ComplianceServiceFailures.SERVICE;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ComplianceRecordProvider;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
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

  private final ComplianceServiceClient complianceServiceClient;
  private final ComplianceRecordMapper mapper;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public ComplianceRecord complianceRecordOf(UUID exchangeId) {
    ComplianceRecordResponse answer;
    try {
      answer = complianceServiceClient.getComplianceRecord(exchangeId);
    } catch (ComplianceServiceException e) {
      throw ComplianceServiceFailures.translate(e);
    }
    if (answer == null || answer.exchangeId() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "no record, or a record without its Exchange",
        null);
    }
    if (!exchangeId.equals(answer.exchangeId())) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "the record of another Exchange", null);
    }
    try {
      return mapper.toDomain(answer);
    } catch (NullPointerException | IllegalArgumentException e) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "a record missing a field or with a bad amount",
        e);
    }
  }
}
