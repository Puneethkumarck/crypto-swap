package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import java.util.Optional;
import java.util.UUID;

// The notices Exchanges were sent (#41), at most one of each kind per Exchange.
public interface NoticeRepository {

  // The notice of this kind recorded for the Exchange of this internal id, if any.
  Optional<Notice> find(UUID exchangeId, NoticeKind kind);

  // False, and nothing written, when a notice of its kind is already recorded for its Exchange: another delivery of
  // the same Status change got there first.
  boolean record(Notice notice);
}
