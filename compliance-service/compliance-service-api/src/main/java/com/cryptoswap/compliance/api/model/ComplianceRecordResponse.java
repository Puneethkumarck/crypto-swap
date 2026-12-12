package com.cryptoswap.compliance.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ComplianceRecordResponse(
  UUID exchangeId,
  List<RecipientAddressScreening> recipientAddressScreenings,
  List<DepositScreening> depositScreenings,
  List<ReviewDecision> reviewDecisions,
  List<KycDocument> kycDocuments) {

  public record RecipientAddressScreening(
    Asset asset,
    String address,
    ScreeningResult result,
    Decision decision,
    Instant screenedAt,
    @Nullable String reference) {
  }

  public record DepositScreening(
    String reference,
    Asset asset,
    String depositAddress,
    String transactionHash,
    BigDecimal amount,
    ScreeningResult result,
    Decision decision,
    Instant screenedAt) {
  }

  public record ReviewDecision(
    String idempotencyKey,
    ReviewOutcome outcome,
    String operator,
    Instant decidedAt,
    @Nullable String depositReference) {

    public ReviewDecision(String idempotencyKey, ReviewOutcome outcome, String operator, Instant decidedAt) {
      this(idempotencyKey, outcome, operator, decidedAt, null);
    }
  }

  public record KycDocument(
    String idempotencyKey,
    String documentReference,
    String operator,
    Instant linkedAt) {
  }
}
