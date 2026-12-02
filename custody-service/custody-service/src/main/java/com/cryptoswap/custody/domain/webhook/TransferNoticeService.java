package com.cryptoswap.custody.domain.webhook;

import com.cryptoswap.custody.domain.deposit.DepositCommandHandler;
import com.cryptoswap.custody.domain.transfer.TransferConfirmationService;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.model.core.VendorTransfer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Handles the custody vendor's transfer webhook (ADR-0012). The webhook is only a hint: its
// signature is checked, it names a transfer in one of our wallets, and the transfer is fetched
// from the vendor and acted on as the vendor reports it. Coins received into the wallet of the
// Deposit Addresses are deposits; coins received into a holding wallet never are; coins sent may
// settle one of our transfers. Not transactional: the vendor is called with no transaction open,
// and the handlers record in their own.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferNoticeService {

  private final Wallet wallet;
  private final DepositCommandHandler deposits;
  private final TransferConfirmationService confirmations;

  public void receive(byte[] body, @Nullable String signature) {
    var notice = wallet.readTransferNotice(body, signature);
    if (notice.isEmpty()) {
      return;
    }
    switch (wallet.fetchTransfer(notice.get())) {
      case VendorTransfer.Send send -> confirmations.receive(send.outgoing());
      case VendorTransfer.Receive receive when notice.get().wallet() == WalletSource.HOLDING ->
        log.info("Transfer into a holding wallet is never a deposit transferId={} asset={}",
          receive.incoming().transferId(), notice.get().asset());
      case VendorTransfer.Receive receive -> deposits.record(receive.incoming());
    }
  }
}
