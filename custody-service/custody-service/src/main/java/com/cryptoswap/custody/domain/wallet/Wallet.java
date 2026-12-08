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

public interface Wallet {

  String issueDepositAddress(Asset asset);

  boolean isValidAddress(Asset asset, String address);

  Optional<TransferNotice> readTransferNotice(byte[] body, @Nullable String signature);

  VendorTransfer fetchTransfer(TransferNotice notice);

  VendorSend send(TransferOrder order);

  Optional<VendorSend> findSent(TransferOrder order);

  CryptoAmount estimateNetworkFee(Asset asset);

  WalletAccount accountOf(Asset asset);

  WalletAccount holdingAccountOf(Asset asset);

  String holdingAddressOf(Asset asset);

  List<TransferWebhook> transferWebhooks(WalletAccount account);

  void addTransferWebhook(WalletAccount account, int confirmations);

  void removeTransferWebhook(WalletAccount account, TransferWebhook webhook);
}
