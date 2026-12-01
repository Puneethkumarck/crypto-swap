package com.cryptoswap.custody.domain.wallet;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.transfer.model.core.TransferOrder;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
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

  // Asks the vendor to send the order under its dedupe key. Sent when it accepted the send with a
  // transaction hash; Refused when it refused the request itself (400, 422 such as insufficient
  // funds), with its status and error code, or reports the send as one that moved no coins. Throws
  // WalletServerException when it is unavailable, and TransferUnconfirmedException when it took the
  // send without a hash, replaced it, or answered another 4xx (our configuration, a timeout, a
  // conflict): in each the send may still happen, or needs an operator.
  VendorSend send(TransferOrder order);

  // The vendor's send under the order's dedupe key: empty when it has none, Refused when it
  // reports that send rejected, failed or removed, so no coins moved. Throws as send does.
  Optional<VendorSend> findSent(TransferOrder order);

  // The vendor's current network fee for one transfer of the Asset, in the Asset the fee is paid
  // in (Asset.feeAsset).
  CryptoAmount estimateNetworkFee(Asset asset);
}
