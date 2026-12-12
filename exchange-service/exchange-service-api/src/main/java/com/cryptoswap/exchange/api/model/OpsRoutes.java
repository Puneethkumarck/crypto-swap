package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class OpsRoutes {

  public static final String CREATION_PAUSES = "/ops/v1/creation-pauses";
  public static final String PAUSE_CREATION = "/ops/v1/creation-pauses/pause";
  public static final String RESUME_CREATION = "/ops/v1/creation-pauses/resume";
  public static final String OPERATOR_ACTIONS = "/ops/v1/operator-actions";
  public static final String EXCHANGES = "/ops/v1/exchanges";
  public static final String EXCHANGE = "/ops/v1/exchanges/{exchangeId}";
  public static final String EXCHANGE_POSTINGS = "/ops/v1/exchanges/{exchangeId}/postings";
  public static final String EXCHANGE_COMPLIANCE_RECORD = "/ops/v1/exchanges/{exchangeId}/compliance-record";
  public static final String EXCHANGE_REFUND_ADDRESS = "/ops/v1/exchanges/{exchangeId}/refund-address";
  public static final String EXCHANGE_ACTION_LINK = "/ops/v1/exchanges/{exchangeId}/action-link";
  public static final String EXCHANGE_REVIEW_DECISION = "/ops/v1/exchanges/{exchangeId}/review-decision";
  public static final String EXCHANGE_RECOVERY = "/ops/v1/exchanges/{exchangeId}/recovery";
  public static final String EXCHANGE_HELD_REFUND_ADDRESS = "/ops/v1/exchanges/{exchangeId}/held-refund-address";
  public static final String EXCHANGE_KYC_DOCUMENTS = "/ops/v1/exchanges/{exchangeId}/kyc-documents";
  public static final String UNASSIGNED_DEPOSITS = "/ops/v1/unassigned-deposits";
  public static final String RETURN_UNASSIGNED_DEPOSIT = "/ops/v1/unassigned-deposits/{unassignedDepositId}/return";
  public static final String RETRY_UNASSIGNED_POSTING = "/ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry";
  public static final String RETURN_EXTRA_DEPOSIT = "/ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/return";
  public static final String CLOSE_EXTRA_DEPOSIT = "/ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/close";
  public static final String RETRY_EXTRA_DEPOSIT = "/ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/retry";
  public static final String COOLDOWN_DEPOSIT_REVIEW_DECISION = "/ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/review-decision";
  public static final String RESCREEN_COOLDOWN_DEPOSIT = "/ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/re-screen";
  public static final String COOLDOWN_DEPOSIT_REPORT = "/ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/report";
  public static final String WRITE_OFFS = "/ops/v1/write-offs";
  public static final String APPROVE_WRITE_OFF = "/ops/v1/write-offs/{writeOffId}/approval";
  public static final String REJECT_WRITE_OFF = "/ops/v1/write-offs/{writeOffId}/rejection";
  public static final String RETRY_WRITE_OFF_POSTING = "/ops/v1/write-offs/{writeOffId}/posting-retry";
  public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
}
