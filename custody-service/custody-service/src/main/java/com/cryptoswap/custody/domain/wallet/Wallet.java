package com.cryptoswap.custody.domain.wallet;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.transfer.model.core.TransferOrder;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.VendorTransfer;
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

  // The transfer as the vendor's API reports it, from the wallet the notice names: coins received,
  // or coins sent with what the vendor reports about the send (a replaced send followed to the
  // transfer that replaced it, as for findSent).
  VendorTransfer fetchTransfer(TransferNotice notice);

  // Asks the vendor to send the order under its dedupe key, and answers one VendorSend per kind of
  // answer: Sent with a transaction hash; Refused or RefusedUnderItsKey when it refused the request
  // itself (400, 422), by whether its error code may be about the dedupe key; MovedNoCoins when it
  // reports the send as one that moved no coins; AwaitingApproval when it holds the send for an
  // approval. A send the vendor replaced is followed to the transfer that replaced it, at most a few
  // times, and answered as that transfer; ReplacedUnresolved when it cannot be read. Throws
  // SendNotTakenException when it never took the send (no connection, 429, 418),
  // WalletServerException when it is otherwise unavailable, and TransferUnconfirmedException when
  // it took the send without a hash, or answered another 4xx: in each the send may still happen, or
  // needs an operator.
  VendorSend send(TransferOrder order);

  // The vendor's send under the order's dedupe key: empty when it has none, MovedNoCoins when it
  // reports that send rejected, failed or removed, Sent with whether it is confirmed on chain.
  // Throws as send does.
  Optional<VendorSend> findSent(TransferOrder order);

  // The vendor's current network fee for one transfer of the Asset, in the Asset the fee is paid
  // in (Asset.feeAsset).
  CryptoAmount estimateNetworkFee(Asset asset);

  // The vendor wallet that holds the Asset's Deposit Addresses. Calls nothing.
  WalletAccount accountOf(Asset asset);

  // The Asset's holding wallet for unclaimed funds. Calls nothing.
  WalletAccount holdingAccountOf(Asset asset);

  // The address of the Asset's holding wallet that a move to it is sent to. Calls nothing.
  String holdingAddressOf(Asset asset);

  // The wallet's transfer webhooks that call our webhook route; webhooks of another type or URL
  // are not ours and are left out. For a wallet that holds a token Asset, the listing includes
  // the webhooks of its tokens.
  List<TransferWebhook> transferWebhooks(WalletAccount account);

  // Registers a transfer webhook on the wallet that calls our webhook route once a transfer
  // reaches the confirmations, for every Asset the wallet holds, and for transfers that fail.
  void addTransferWebhook(WalletAccount account, int confirmations);

  // Removes one of our transfer webhooks from the wallet, by the vendor's id for it.
  void removeTransferWebhook(WalletAccount account, TransferWebhook webhook);
}
