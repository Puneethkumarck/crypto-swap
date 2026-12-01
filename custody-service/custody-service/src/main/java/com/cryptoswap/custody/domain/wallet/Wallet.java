package com.cryptoswap.custody.domain.wallet;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.WalletAccount;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// Our own interface to the custody vendor, so the vendor can be replaced (ADR-0004). The
// methods that call the vendor throw WalletServerException when it fails or cannot be reached,
// WalletClientException when it refuses the request, and WalletResponseException when its
// answer breaks the contract.
public interface Wallet {

  String issueDepositAddress(Asset asset);

  boolean isValidAddress(Asset asset, String address);

  // Verifies a vendor webhook's signature over its raw body and reads which transfer it is
  // about (ADR-0012). Calls nothing. Throws WebhookSignatureException without a valid
  // signature and InvalidWebhookException for a signed body it cannot read; empty for a signed
  // webhook that is not about a transfer in one of our wallets.
  Optional<TransferNotice> readTransferNotice(byte[] body, @Nullable String signature);

  // The transfer as the vendor's API reports it.
  IncomingTransfer fetchTransfer(TransferNotice notice);

  // The vendor wallet that holds the Asset's Deposit Addresses. Calls nothing.
  WalletAccount accountOf(Asset asset);

  // The wallet's transfer webhooks that call our webhook route; webhooks of another type or URL
  // are not ours and are left out. For a wallet that holds a token Asset, the listing includes
  // the webhooks of its tokens.
  List<TransferWebhook> transferWebhooks(WalletAccount account);

  // Registers a transfer webhook on the wallet that calls our webhook route once a transfer
  // reaches the confirmations, for every Asset the wallet holds.
  void addTransferWebhook(WalletAccount account, int confirmations);

  // Removes one of our transfer webhooks from the wallet, by the vendor's id for it.
  void removeTransferWebhook(WalletAccount account, TransferWebhook webhook);
}
