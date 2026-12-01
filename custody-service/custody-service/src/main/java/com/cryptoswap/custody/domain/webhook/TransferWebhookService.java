package com.cryptoswap.custody.domain.webhook;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.WalletAccount;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

// The custody vendor fires a transfer webhook only when a transfer reaches the webhook's
// confirmations, so each wallet needs one webhook at 0 (first sight) and one at each required
// count of the Assets it holds. Missing ones are added; drift is reported and never removed, as
// a webhook may have been set up by hand for a reason this service does not know. Each wallet is
// reconciled whatever happens to the others; a run that fails on any wallet throws once every
// wallet has had its turn, and the next run lists each wallet again before adding anything.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferWebhookService {

  static final int FIRST_SIGHT = 0;

  private final Wallet wallet;
  private final ConfirmationThresholds thresholds;

  public void reconcile() {
    var failures = new ArrayList<RuntimeException>();
    neededPerAccount().forEach((account, needed) -> {
      try {
        reconcile(account, needed);
      } catch (WalletServerException | WalletClientException | WalletResponseException e) {
        log.error("Reconciling a wallet's transfer webhooks failed; the other wallets are still reconciled coin={} "
          + "walletId={}", account.coin(), account.walletId(), e);
        failures.add(e);
      }
    });
    if (!failures.isEmpty()) {
      throw TransferWebhookReconciliationException.walletsFailed(failures);
    }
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
    var webhooks = wallet.transferWebhooks(account);
    var delivering = webhooks.stream()
      .filter(TransferWebhook::usable)
      .map(TransferWebhook::confirmations)
      .collect(Collectors.toSet());
    for (var webhook : webhooks) {
      var confirmations = webhook.confirmations();
      if (!needed.contains(confirmations)) {
        log.warn("A transfer webhook calls us at confirmations no Asset of the wallet needs; it is left in place "
          + "coin={} walletId={} confirmations={}", account.coin(), account.walletId(), confirmations);
      } else if (!webhook.usable() && delivering.contains(confirmations)) {
        log.warn("A transfer webhook calls us but cannot deliver every transfer (suspended, or missing the wallet's "
          + "token transfers); a usable one at the same confirmations is in place, so none is added coin={} "
          + "walletId={} confirmations={}", account.coin(), account.walletId(), confirmations);
      } else if (!webhook.usable()) {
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
