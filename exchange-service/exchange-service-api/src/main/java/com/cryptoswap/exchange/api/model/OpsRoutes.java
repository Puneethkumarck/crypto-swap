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
}
