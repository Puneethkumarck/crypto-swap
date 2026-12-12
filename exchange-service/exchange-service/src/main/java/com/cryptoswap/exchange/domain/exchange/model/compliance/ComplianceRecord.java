package com.cryptoswap.exchange.domain.exchange.model.compliance;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ComplianceRecord(
  UUID exchangeId,
  List<RecipientAddressScreening> recipientAddressScreenings,
  List<DepositScreening> depositScreenings,
  List<ReviewDecision> reviewDecisions,
  List<KycDocument> kycDocuments) {

  public ComplianceRecord {
    Objects.requireNonNull(exchangeId, "exchangeId");
    recipientAddressScreenings = List.copyOf(
      Objects.requireNonNull(recipientAddressScreenings, "recipientAddressScreenings"));
    depositScreenings = List.copyOf(Objects.requireNonNull(depositScreenings, "depositScreenings"));
    reviewDecisions = List.copyOf(Objects.requireNonNull(reviewDecisions, "reviewDecisions"));
    kycDocuments = List.copyOf(Objects.requireNonNull(kycDocuments, "kycDocuments"));
  }

  public record RecipientAddressScreening(Asset asset, String address,
    ScreeningResult result, ScreeningDecision decision, Instant screenedAt, @Nullable String reference) {

    public RecipientAddressScreening {
      Objects.requireNonNull(asset, "asset");
      Objects.requireNonNull(address, "address");
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(decision, "decision");
      Objects.requireNonNull(screenedAt, "screenedAt");
    }
  }

  public record DepositScreening(String reference, String depositAddress, String transactionHash,
    CryptoAmount amount, ScreeningResult result, ScreeningDecision decision, Instant screenedAt) {

    public DepositScreening {
      Objects.requireNonNull(reference, "reference");
      Objects.requireNonNull(depositAddress, "depositAddress");
      Objects.requireNonNull(transactionHash, "transactionHash");
      Objects.requireNonNull(amount, "amount");
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(decision, "decision");
      Objects.requireNonNull(screenedAt, "screenedAt");
    }
  }

  public record ReviewDecision(String idempotencyKey, ReviewOutcome outcome, String operator, Instant decidedAt,
    @Nullable String depositReference) {

    public ReviewDecision(String idempotencyKey, ReviewOutcome outcome, String operator, Instant decidedAt) {
      this(idempotencyKey, outcome, operator, decidedAt, null);
    }

    public ReviewDecision {
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
      Objects.requireNonNull(outcome, "outcome");
      Objects.requireNonNull(operator, "operator");
      Objects.requireNonNull(decidedAt, "decidedAt");
    }
  }

  public record KycDocument(String idempotencyKey, String documentReference, String operator, Instant linkedAt) {

    public KycDocument {
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
      Objects.requireNonNull(documentReference, "documentReference");
      Objects.requireNonNull(operator, "operator");
      Objects.requireNonNull(linkedAt, "linkedAt");
    }
  }

  public Optional<DepositScreening> depositScreening(String reference) {
    return depositScreenings.stream().filter(each -> each.reference().equals(reference)).findFirst();
  }
}
