package com.cryptoswap.custody.domain.webhook;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.WalletAccount;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

// The custody vendor fires a transfer webhook only when a transfer reaches the webhook's
// confirmations, so each wallet needs one webhook at 0 (first sight) and one at each required
// count of the Assets it holds. Missing ones are added; drift is reported and never removed, as
// a webhook may have been set up by hand for a reason this service does not know.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferWebhookService {

  static final int FIRST_SIGHT = 0;

  private final Wallet wallet;
  private final ConfirmationThresholds thresholds;

  public void reconcile() {
    neededPerAccount().forEach(this::reconcile);
  }

  private Map<WalletAccount, SortedSet<Integer>> neededPerAccount() {
    var needed = new LinkedHashMap<WalletAccount, SortedSet<Integer>>();
    for (var asset : Asset.values()) {
      var account = needed.computeIfAbsent(wallet.accountOf(asset), ignored -> new TreeSet<>(List.of(FIRST_SIGHT)));
      account.add(thresholds.requiredFor(asset));
    }
    return needed;
  }

  private void reconcile(WalletAccount account, SortedSet<Integer> needed) {
    var delivering = new HashSet<Integer>();
    for (var webhook : wallet.transferWebhooks(account)) {
      var confirmations = webhook.confirmations();
      if (!needed.contains(confirmations)) {
        log.warn("A transfer webhook calls us at confirmations no Asset of the wallet needs; it is left in place "
          + "coin={} walletId={} confirmations={}", account.coin(), account.walletId(), confirmations);
      } else if (webhook.usable()) {
        delivering.add(confirmations);
      } else {
        log.warn("A transfer webhook calls us but cannot deliver every transfer (suspended, or missing the wallet's "
          + "token transfers); another is added coin={} walletId={} confirmations={}", account.coin(),
          account.walletId(), confirmations);
      }
    }
    for (var confirmations : needed) {
      if (!delivering.contains(confirmations)) {
        wallet.addTransferWebhook(account, confirmations);
        log.info("Added a transfer webhook coin={} walletId={} confirmations={}", account.coin(), account.walletId(),
          confirmations);
      }
    }
  }
}
