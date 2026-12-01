package com.cryptoswap.custody.domain.deposit;

import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Turns the custody vendor's webhook into deposit notifications (ADR-0012). The webhook is only
// a hint: its signature is checked, it names a transfer, and the transfer is fetched from the
// vendor and recorded as the vendor reports it. Not transactional: the vendor is called with no
// transaction open, and the handler records in its own.
@Service
@RequiredArgsConstructor
public class DepositNotificationService {

  private final Wallet wallet;
  private final DepositCommandHandler handler;

  public List<DepositNotified> receive(byte[] body, @Nullable String signature) {
    var notice = wallet.readTransferNotice(body, signature);
    if (notice.isEmpty()) {
      return List.of();
    }
    return handler.record(wallet.fetchTransfer(notice.get()));
  }
}
