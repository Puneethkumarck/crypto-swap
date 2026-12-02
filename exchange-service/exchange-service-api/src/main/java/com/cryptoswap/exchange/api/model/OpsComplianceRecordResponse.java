package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// An Exchange's compliance record as compliance-service holds it (#3, story 109), each list oldest first.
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
    Instant screenedAt) {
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
    ReviewOutcome outcome,
    String operator,
    Instant decidedAt) {
  }

  public record KycDocument(
    String idempotencyKey,
    String documentReference,
    String operator,
    Instant linkedAt) {
  }
}
