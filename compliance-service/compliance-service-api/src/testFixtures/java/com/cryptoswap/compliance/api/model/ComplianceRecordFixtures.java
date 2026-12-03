package com.cryptoswap.compliance.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Compliance records as compliance-service answers them on GET /internal/v1/compliance-records/{exchangeId}.
@NoArgsConstructor(access = PRIVATE)
public final class ComplianceRecordFixtures {

  public static final String SOME_SCREENED_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  public static final String SOME_DEPOSIT_ADDRESS = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh";
  public static final String SOME_TRANSACTION_HASH = "9f2c4e6a8b0d1f3e5a7c9e1b3d5f7a9c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f";
  public static final String SOME_KYC_IDEMPOTENCY_KEY = "KYC-1";
  public static final Instant SOME_SCREENED_AT = Instant.parse("2026-12-02T10:15:31.000001Z");
  public static final Instant SOME_DEPOSIT_SCREENED_AT = Instant.parse("2026-12-02T11:16:00.000002Z");
  public static final Instant SOME_DECIDED_AT = Instant.parse("2026-12-02T12:00:00.000003Z");
  public static final Instant SOME_LINKED_AT = Instant.parse("2026-12-02T11:45:00.000004Z");

  // Nothing on record for the Exchange.
  public static ComplianceRecordResponse emptyComplianceRecord(UUID exchangeId) {
    return new ComplianceRecordResponse(exchangeId, List.of(), List.of(), List.of(), List.of());
  }

  // A record with one of each: the Recipient Address cleared at creation, the 0.5 BTC deposit flagged and held, a
  // KYC document linked and a release by ops-alice.
  public static ComplianceRecordResponse fullComplianceRecord(UUID exchangeId) {
    return new ComplianceRecordResponse(exchangeId,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.ETH, SOME_SCREENED_ADDRESS,
        ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT)),
      List.of(new ComplianceRecordResponse.DepositScreening(exchangeId + ":DEPOSIT_SCREENING_TRIGGERED", Asset.BTC,
        SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), ScreeningResult.FLAGGED, Decision.HOLD,
        SOME_DEPOSIT_SCREENED_AT)),
      List.of(new ComplianceRecordResponse.ReviewDecision(ReviewFixtures.SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE,
        ReviewFixtures.SOME_OPERATOR, SOME_DECIDED_AT)),
      List.of(new ComplianceRecordResponse.KycDocument(SOME_KYC_IDEMPOTENCY_KEY, ReviewFixtures.SOME_DOCUMENT_REFERENCE,
        ReviewFixtures.SOME_OPERATOR, SOME_LINKED_AT)));
  }
}
