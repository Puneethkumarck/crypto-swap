package com.cryptoswap.ledger.client;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface LedgerServiceClient {

  List<AccountBalanceResponse> findBalances(@Nullable Account account, @Nullable Asset asset);

  PostingPageResponse findPostingsOfExchange(UUID exchangeId, int page, int size);
}
