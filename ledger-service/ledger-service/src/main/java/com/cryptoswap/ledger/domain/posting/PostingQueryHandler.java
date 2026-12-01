package com.cryptoswap.ledger.domain.posting;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.AccountBalance;
import com.cryptoswap.ledger.domain.posting.model.core.NetBalance;
import com.cryptoswap.ledger.domain.posting.model.core.PostingPage;
import lombok.RequiredArgsConstructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Reads the Ledger.
@Component
@RequiredArgsConstructor
public class PostingQueryHandler {

  private final PostingRepository postingRepository;

  // The balance of every account in every Asset, zero where nothing was posted, narrowed to one account or one
  // Asset when given. Ordered by account, then Asset.
  @Transactional(readOnly = true)
  public List<AccountBalance> findBalances(@Nullable Account account, @Nullable Asset asset) {
    var net = postingRepository.findNetBalances().stream()
      .collect(Collectors.toMap(balance -> key(balance.account(), balance.asset()),
        NetBalance::debitMinusCredit));
    var balances = new ArrayList<AccountBalance>();
    for (var eachAccount : narrowed(Account.values(), account)) {
      for (var eachAsset : narrowed(Asset.values(), asset)) {
        balances.add(AccountBalance.of(eachAccount,
          net.getOrDefault(key(eachAccount, eachAsset), CryptoAmount.zero(eachAsset))));
      }
    }
    return List.copyOf(balances);
  }

  // The Postings of one Exchange, oldest first.
  @Transactional(readOnly = true)
  public PostingPage findPostingsOfExchange(UUID exchangeId, int page, int size) {
    return postingRepository.findByExchangeId(exchangeId, page, size);
  }

  private static String key(Account account, Asset asset) {
    return account + "/" + asset;
  }

  private static <T> List<T> narrowed(T[] all, @Nullable T only) {
    return only == null ? Arrays.asList(all) : List.of(only);
  }
}
