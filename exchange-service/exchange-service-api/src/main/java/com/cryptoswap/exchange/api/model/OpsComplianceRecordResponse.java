package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record OpsComplianceRecordResponse(
  UUID exchangeId,
  List<RecipientAddressScreening> recipientAddressScreenings,
  List<DepositScreening> depositScreenings,
  List<ReviewDecision> reviewDecisions,
  List<KycDocument> kycDocuments) {

  public record RecipientAddressScreening(
    Asset asset,
    String address,
    ScreeningResult result,
    ScreeningDecision decision,
    Instant screenedAt,
    @Nullable String reference) {
  }

  public record DepositScreening(
    String reference,
    String depositAddress,
    String transactionHash,
    CryptoAmountResponse amount,
    ScreeningResult result,
    ScreeningDecision decision,
    Instant screenedAt) {
  }

  public record ReviewDecision(
    String idempotencyKey,
    ComplianceReviewOutcome outcome,
    String operator,
    Instant decidedAt,
    @Nullable String depositReference) {
  }

  public record KycDocument(
    String idempotencyKey,
    String documentReference,
    String operator,
    Instant linkedAt) {
  }
}
