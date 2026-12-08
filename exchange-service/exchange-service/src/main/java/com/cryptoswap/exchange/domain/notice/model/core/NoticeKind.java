package com.cryptoswap.exchange.domain.notice.model.core;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import org.jspecify.annotations.Nullable;

public enum NoticeKind {

  APPROVAL_NEEDED(ActionTokenPurpose.APPROVAL_NEEDED_NOTICE), REFUND_ADDRESS_NEEDED(
    ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE), FINISHED(null);

  private final @Nullable ActionTokenPurpose tokenPurpose;

  NoticeKind(@Nullable ActionTokenPurpose tokenPurpose) {
    this.tokenPurpose = tokenPurpose;
  }

  public @Nullable ActionTokenPurpose tokenPurpose() {
    return tokenPurpose;
  }
}
