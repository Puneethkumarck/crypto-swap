package com.cryptoswap.compliance.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// An Exchange's compliance record, each list oldest first.
public record ComplianceRecordResponse(
  UUID exchangeId,
  List<RecipientAddressScreening> recipientAddressScreenings,
  List<DepositScreening> depositScreenings) {

  public record RecipientAddressScreening(
    Asset asset,
    String address,
    ScreeningResult result,
    Decision decision,
    Instant screenedAt) {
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
}
