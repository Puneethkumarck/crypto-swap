package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import java.util.UUID;

// An Exchange's compliance record, read from compliance-service for the Ops Console (#36). Throws
// DependencyUnavailableException when compliance-service cannot answer now, and DependencyRefusedException when it
// refuses the read or answers something unusable, such as another Exchange's record.
public interface ComplianceRecordProvider {

  ComplianceRecord complianceRecordOf(UUID exchangeId);
}
