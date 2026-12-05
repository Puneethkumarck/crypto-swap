package com.cryptoswap.exchange.infrastructure.db.notice;

import com.cryptoswap.exchange.domain.notice.NoticeRepository;
import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

// A notice is inserted, never merged, so a second notice of one kind for one Exchange breaks the primary key and is
// refused rather than written over the first (#41). @Repository has Spring translate the refusal to a
// DataIntegrityViolationException, as a Spring Data repository's would be.
@Repository
@RequiredArgsConstructor
public class NoticeRepositoryAdapter implements NoticeRepository {

  private final NoticeJpaRepository notices;
  private final EntityManager entityManager;

  @Override
  @Transactional(readOnly = true)
  public Optional<Notice> find(UUID exchangeId, NoticeKind kind) {
    return notices.findById(new NoticeKey(exchangeId, kind.name())).map(NoticeRepositoryAdapter::toDomain);
  }

  @Override
  @Transactional
  public void save(Notice notice) {
    var entity = new NoticeEntity();
    entity.setKey(new NoticeKey(notice.exchangeId(), notice.kind().name()));
    entity.setOutcome(notice.outcome().name());
    entity.setMessageId(notice.messageId());
    entity.setRecordedAt(notice.recordedAt());
    entityManager.persist(entity);
    entityManager.flush();
  }

  private static Notice toDomain(NoticeEntity entity) {
    var key = Objects.requireNonNull(entity.getKey(), "key");
    return new Notice(Objects.requireNonNull(key.getExchangeId(), "exchangeId"),
      NoticeKind.valueOf(Objects.requireNonNull(key.getKind(), "kind")),
      NoticeOutcome.valueOf(Objects.requireNonNull(entity.getOutcome(), "outcome")), entity.getMessageId(),
      Objects.requireNonNull(entity.getRecordedAt(), "recordedAt"));
  }
}
