package com.cryptoswap.ledger.client;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What other services read from ledger-service. Every failure, a refused call or an unreachable service, is a
// LedgerServiceException.
public interface LedgerServiceClient {

  // The balance of every account in every Asset, narrowed to one account or one Asset when given.
  List<AccountBalanceResponse> findBalances(@Nullable Account account, @Nullable Asset asset);

  // One page of an Exchange's Postings, oldest first; page from 0, size at most 100.
  PostingPageResponse findPostingsOfExchange(UUID exchangeId, int page, int size);
}
