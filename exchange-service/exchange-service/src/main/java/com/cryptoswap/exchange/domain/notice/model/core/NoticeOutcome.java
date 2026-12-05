package com.cryptoswap.exchange.domain.notice.model.core;

// What became of a notice (#41): the email vendor took it (SENT), or refused it for its recipient, an address it
// will not deliver to (UNDELIVERABLE). Either way the notice is not sent again.
public enum NoticeOutcome {

  SENT, UNDELIVERABLE
}
