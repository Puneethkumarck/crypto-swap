package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import java.util.Optional;
import java.util.UUID;

public interface NoticeRepository {

  Optional<Notice> find(UUID exchangeId, NoticeKind kind);

  boolean record(Notice notice);
}
