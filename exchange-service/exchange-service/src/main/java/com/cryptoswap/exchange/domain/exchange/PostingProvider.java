package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;

// An Exchange's Postings, read from the Ledger for the Ops Console (#36). Throws DependencyUnavailableException when
// the Ledger cannot answer now, and DependencyRefusedException when it refuses the read or answers something
// unusable.
public interface PostingProvider {

  PostingPage postingsOf(ListPostingsQuery query);
}
