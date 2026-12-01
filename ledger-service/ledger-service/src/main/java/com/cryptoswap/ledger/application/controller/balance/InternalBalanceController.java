package com.cryptoswap.ledger.application.controller.balance;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.application.controller.mapper.LedgerResponseMapper;
import com.cryptoswap.ledger.domain.posting.PostingQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Internal routes are admitted by the private network (ADR-0017). The answer is the fixed grid of accounts by
// Assets, so it is not paged.
@RestController
@RequestMapping("/internal/v1/balances")
@RequiredArgsConstructor
class InternalBalanceController {

  private final PostingQueryHandler queryHandler;
  private final LedgerResponseMapper mapper;

  @GetMapping
  List<AccountBalanceResponse> findBalances(@RequestParam(required = false) @Nullable Account account,
    @RequestParam(required = false) @Nullable Asset asset) {
    return queryHandler.findBalances(mapper.toDomain(account), mapper.toDomain(asset)).stream()
      .map(mapper::toResponse)
      .toList();
  }
}
