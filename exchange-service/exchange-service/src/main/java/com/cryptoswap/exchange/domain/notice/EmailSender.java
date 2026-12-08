package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;

public interface EmailSender {

  EmailReceipt send(Email email);
}
