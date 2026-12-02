package com.cryptoswap.custody.domain.webhook;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook.Condition;
import com.cryptoswap.custody.domain.wallet.model.core.WalletAccount;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

// The custody vendor fires a transfer webhook only when a transfer reaches the webhook's
// confirmations, so each wallet of Deposit Addresses needs one webhook at 0 (first sight, and
// again at confirmation) and one at each required count of the Assets it holds, and each holding
// wallet one at 0. Missing ones are added. A suspended webhook of ours at a needed
// count is removed once a usable one is in place: the vendor cannot resume it, and it holds one of
// the ten webhooks a wallet may have of a type. Every other drift is reported and left in place,
// as a webhook may have been set up by hand for a reason this service does not know. Each wallet,
// and each count of a wallet, is reconciled whatever happens to the others; a run that fails
// anywhere throws once everything has had its turn, and the next run lists each wallet again.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferWebhookService {

  static final int FIRST_SIGHT = 0;

  private final Wallet wallet;
  private final ConfirmationThresholds thresholds;

  public void reconcile() {
    var failures = new ArrayList<RuntimeException>();
    neededPerAccount().forEach((account, needed) -> failures.addAll(reconcile(account, needed)));
    if (!failures.isEmpty()) {
      throw TransferWebhookReconciliationException.callsFailed(failures);
    }
  }

  private Map<WalletAccount, SortedSet<Integer>> neededPerAccount() {
    var needed = new LinkedHashMap<WalletAccount, SortedSet<Integer>>();
    for (var asset : Asset.values()) {
      var account = needed.computeIfAbsent(wallet.accountOf(asset), ignored -> new TreeSet<>(List.of(FIRST_SIGHT)));
      account.add(thresholds.requiredFor(asset));
    }
    // A holding wallet receives no deposits; its webhook at first sight also fires when a send out
    // of it confirms (#85).
    for (var asset : Asset.values()) {
      needed.computeIfAbsent(wallet.holdingAccountOf(asset), ignored -> new TreeSet<>(List.of(FIRST_SIGHT)));
    }
    return needed;
  }

  // The vendor calls that failed for the wallet.
  private List<RuntimeException> reconcile(WalletAccount account, SortedSet<Integer> needed) {
    List<TransferWebhook> webhooks;
    try {
      webhooks = wallet.transferWebhooks(account);
    } catch (WalletServerException | WalletClientException | WalletResponseException e) {
      log.error("Listing a wallet's transfer webhooks failed; the other wallets are still reconciled coin={} "
        + "walletId={}", account.coin(), account.walletId(), e);
      return List.of(e);
    }
    var delivering = webhooks.stream()
      .filter(TransferWebhook::usable)
      .map(TransferWebhook::confirmations)
      .collect(Collectors.toCollection(TreeSet::new));
    report(account, needed, webhooks, delivering);
    var failures = new ArrayList<RuntimeException>();
    for (var confirmations : needed) {
      if (!delivering.contains(confirmations)) {
        try {
          wallet.addTransferWebhook(account, confirmations);
          delivering.add(confirmations);
          log.info("Added a transfer webhook coin={} walletId={} confirmations={}", account.coin(),
            account.walletId(), confirmations);
        } catch (WalletServerException | WalletClientException | WalletResponseException e) {
          log.error("Adding a transfer webhook failed; the wallet's other confirmations are still reconciled "
            + "coin={} walletId={} confirmations={}", account.coin(), account.walletId(), confirmations, e);
          failures.add(e);
        }
      }
    }
    for (var webhook : webhooks) {
      var confirmations = webhook.confirmations();
      if (webhook.condition() == Condition.SUSPENDED && needed.contains(confirmations)
        && delivering.contains(confirmations)) {
        try {
          wallet.removeTransferWebhook(account, webhook);
          log.info("Removed a suspended transfer webhook whose replacement is in place coin={} walletId={} "
            + "confirmations={} webhookId={}", account.coin(), account.walletId(), confirmations, webhook.id());
        } catch (WalletServerException | WalletClientException | WalletResponseException e) {
          log.error("Removing a suspended transfer webhook failed coin={} walletId={} confirmations={} "
            + "webhookId={}", account.coin(), account.walletId(), confirmations, webhook.id(), e);
          failures.add(e);
        }
      }
    }
    return failures;
  }

  // delivering: the confirmations a usable webhook delivers before anything is added.
  private static void report(WalletAccount account, Set<Integer> needed, List<TransferWebhook> webhooks,
    Set<Integer> delivering) {
    for (var webhook : webhooks) {
      var confirmations = webhook.confirmations();
      if (!needed.contains(confirmations)) {
        log.warn("A transfer webhook calls us at confirmations no Asset of the wallet needs; it is left in place "
          + "coin={} walletId={} confirmations={}", account.coin(), account.walletId(), confirmations);
      } else if (webhook.condition() == Condition.SUSPENDED) {
        log.warn("A transfer webhook calls us but the custody vendor suspended it; it is removed once a usable one "
          + "at its confirmations is in place coin={} walletId={} confirmations={} webhookId={}", account.coin(),
          account.walletId(), confirmations, webhook.id());
      } else if (webhook.condition() == Condition.MISSING_TOKENS && delivering.contains(confirmations)) {
        log.warn("A transfer webhook calls us but misses the wallet's token transfers; a usable one at the same "
          + "confirmations is in place, so none is added and it is left in place coin={} walletId={} "
          + "confirmations={}", account.coin(), account.walletId(), confirmations);
      } else if (webhook.condition() == Condition.MISSING_TOKENS) {
        log.warn("A transfer webhook calls us but misses the wallet's token transfers; another is added and it is "
          + "left in place coin={} walletId={} confirmations={}", account.coin(), account.walletId(),
          confirmations);
      }
    }
  }
}
