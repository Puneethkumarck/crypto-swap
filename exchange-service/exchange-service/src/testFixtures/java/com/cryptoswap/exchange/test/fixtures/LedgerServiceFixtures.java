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

// What ledger-service answers exchange-service's read of an Exchange's Postings (#36).
@NoArgsConstructor(access = PRIVATE)
public final class LedgerServiceFixtures {

  public static final UUID OTHER_EXCHANGE_ID = UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110");

  // The first page of the fixtures' Exchange's Postings, of the default size.
  public static final PostingsQuery SOME_POSTINGS_READ = new PostingsQuery(SOME_EXCHANGE_ID, 0, 20);

  // The two Postings of OpsExchangeFixtures.SOME_POSTING_PAGE, as ledger-service answers them for the Exchange.
  public static PostingPageResponse somePostingPage(UUID exchangeId) {
    return postingPage(List.of(
      postingResponse(exchangeId, SOME_POSTING_ID, SOME_POSTING_REFERENCE, SOME_POSTED_AT),
      postingResponse(exchangeId, OTHER_POSTING_ID, OTHER_POSTING_REFERENCE, OTHER_POSTED_AT)), 0, 20, 2);
  }

  // What a proxy in front of a crypto-swap service answers while it is down: a 200 whose body is not JSON.
  public static final String NOT_JSON = "<html><body>Down for maintenance</body></html>";

  // A page whose one Posting of the Exchange lacks its Posting ID and time.
  public static String postingsLackingAField(UUID exchangeId) {
    return """
      {"items":[{"exchangeId":"%s","reference":"r","description":"d","entries":[]}],"page":0,"size":20,\
      "totalItems":1}""".formatted(exchangeId);
  }

  // A ledger-service error body whose message is its reason phrase.
  public static ApiError ledgerApiError(String code, String status) {
    return new ApiError(code, status, status, new ApiError.Detail("https://errors.test/ledger/" + code, Map.of()));
  }
}
