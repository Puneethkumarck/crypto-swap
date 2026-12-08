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
