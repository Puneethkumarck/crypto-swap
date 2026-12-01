package com.cryptoswap.ledger.test.kafka;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// The topics of the test profiles, whose resource-name prefix is "test-".
@NoArgsConstructor(access = PRIVATE)
public final class LedgerTopics {

  public static final String POSTING_REQUESTS = "test-ledger-posting-requests";
  public static final String POSTING_RESULTS = "test-ledger-posting-results";
  public static final String POSTING_REQUESTS_DLQ = "test-ledger-posting-requests-dlq";
}
