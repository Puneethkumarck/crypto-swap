package com.cryptoswap.ledger.client;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

// ledger-service's internal routes (ADR-0017). They are admitted by the private network, so no credential is sent.
public interface LedgerServiceFeignClient {

  @GetMapping(value = "/internal/v1/balances", produces = MediaType.APPLICATION_JSON_VALUE)
  List<AccountBalanceResponse> findBalances(
    @RequestParam(value = "account", required = false) @Nullable Account account,
    @RequestParam(value = "asset", required = false) @Nullable Asset asset);

  @GetMapping(value = "/internal/v1/exchanges/{exchangeId}/postings", produces = MediaType.APPLICATION_JSON_VALUE)
  PostingPageResponse findPostingsOfExchange(@PathVariable("exchangeId") UUID exchangeId,
    @RequestParam("page") int page, @RequestParam("size") int size);
}
