package com.cryptoswap.exchange.domain.notice.model.core;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import org.jspecify.annotations.Nullable;

// The three email notices an Exchange with an email can get (ADR-0007, #41): its new Estimate needs the Guest's
// answer, its refund needs a Refund Address, or it is finished. The first two ask for an answer, so each carries an
// action token made for it; the finished notice carries none.
public enum NoticeKind {

  APPROVAL_NEEDED(ActionTokenPurpose.APPROVAL_NEEDED_NOTICE), REFUND_ADDRESS_NEEDED(
    ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE), FINISHED(null);

  private final @Nullable ActionTokenPurpose tokenPurpose;

  NoticeKind(@Nullable ActionTokenPurpose tokenPurpose) {
    this.tokenPurpose = tokenPurpose;
  }

  // The purpose of the action token the notice carries, or null when it carries none.
  public @Nullable ActionTokenPurpose tokenPurpose() {
    return tokenPurpose;
  }
}
