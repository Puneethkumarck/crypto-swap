package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import java.util.UUID;

public interface ComplianceRecordProvider {

  ComplianceRecord complianceRecordOf(UUID exchangeId);
}
