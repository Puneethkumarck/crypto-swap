package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.OTHER_POSTED_AT;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.OTHER_POSTING_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.OTHER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTED_AT;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingPage;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingResponse;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.test.stubs.ledger.PostingsQuery;
import com.cryptoswap.ledger.api.model.ApiError;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class LedgerServiceFixtures {

  public static final UUID OTHER_EXCHANGE_ID = UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110");

  public static final PostingsQuery SOME_POSTINGS_READ = new PostingsQuery(SOME_EXCHANGE_ID, 0, 20);

  public static PostingPageResponse somePostingPage(UUID exchangeId) {
    return postingPage(List.of(
      postingResponse(exchangeId, SOME_POSTING_ID, SOME_POSTING_REFERENCE, SOME_POSTED_AT),
      postingResponse(exchangeId, OTHER_POSTING_ID, OTHER_POSTING_REFERENCE, OTHER_POSTED_AT)), 0, 20, 2);
  }

  public static final String NOT_JSON = "<html><body>Down for maintenance</body></html>";

  public static String postingsLackingAField(UUID exchangeId) {
    return """
      {"items":[{"exchangeId":"%s","reference":"r","description":"d","entries":[]}],"page":0,"size":20,\
      "totalItems":1}""".formatted(exchangeId);
  }

  public static ApiError ledgerApiError(String code, String status) {
    return new ApiError(code, status, status, new ApiError.Detail("https://errors.test/ledger/" + code, Map.of()));
  }
}
