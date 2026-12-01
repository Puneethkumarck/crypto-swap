package com.cryptoswap.compliance.application.controller.record;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.application.controller.record.mapper.ComplianceRecordMapper;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The Ops Console's read of an Exchange's compliance record, through exchange-service. Internal routes are admitted
// by the private network (ADR-0017).
@RestController
@RequestMapping("/internal/v1/compliance-records")
@RequiredArgsConstructor
class InternalComplianceRecordController {

  private final ComplianceRecordQueryHandler queryHandler;
  private final ComplianceRecordMapper mapper;

  @GetMapping("/{exchangeId}")
  ComplianceRecordResponse getComplianceRecord(@PathVariable UUID exchangeId) {
    return mapper.toResponse(queryHandler.find(exchangeId));
  }
}
