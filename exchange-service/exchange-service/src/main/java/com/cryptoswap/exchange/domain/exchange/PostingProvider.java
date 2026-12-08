package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;

public interface PostingProvider {

  PostingPage postingsOf(ListPostingsQuery query);
}
