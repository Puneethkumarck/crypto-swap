package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// exchange-service's Ops Console routes (ADR-0025). Each needs `Authorization: Bearer <key>` with an
// operator's key; the ingress does not forward them.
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
  public static final String UNASSIGNED_DEPOSITS = "/ops/v1/unassigned-deposits";
  public static final String RETURN_UNASSIGNED_DEPOSIT = "/ops/v1/unassigned-deposits/{unassignedDepositId}/return";
  // The header an operator's change (a return, a Refund Address) names its key in: 3 to 36 visible ASCII characters, so a retry of the same return changes
  // nothing.
  public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
}
