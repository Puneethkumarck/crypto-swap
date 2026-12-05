package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;

// Sends an email through the email vendor (ADR-0028). Throws EmailUnavailableException when the vendor cannot be
// reached or gives no usable answer, which may pass later, and EmailRefusedException when it refuses our own
// configuration, which will not.
public interface EmailSender {

  EmailReceipt send(Email email);
}
