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
import jakarta.persistence.PersistenceException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

// A notice is inserted, never merged, so a second notice of one kind for one Exchange breaks the primary key and is
// answered as already recorded rather than written over the first (#41).
@Component
@RequiredArgsConstructor
public class NoticeRepositoryAdapter implements NoticeRepository {

  private final NoticeJpaRepository notices;
  private final EntityManager entityManager;
  private final TransactionTemplate transactions;

  @Override
  @Transactional(readOnly = true)
  public Optional<Notice> find(UUID exchangeId, NoticeKind kind) {
    return notices.findById(new NoticeKey(exchangeId, kind.name())).map(NoticeRepositoryAdapter::toDomain);
  }

  // The insert runs in a transaction of its own, so a duplicate key rolls back only it and is answered as already
  // recorded; any other refusal, such as an Exchange that does not exist, is thrown.
  @Override
  public boolean record(Notice notice) {
    var key = new NoticeKey(notice.exchangeId(), notice.kind().name());
    var entity = new NoticeEntity();
    entity.setKey(key);
    entity.setOutcome(notice.outcome().name());
    entity.setMessageId(notice.messageId());
    entity.setRecordedAt(notice.recordedAt());
    try {
      transactions.executeWithoutResult(status -> {
        entityManager.persist(entity);
        entityManager.flush();
      });
      return true;
    } catch (PersistenceException e) {
      if (notices.existsById(key)) {
        return false;
      }
      throw e;
    }
  }

  private static Notice toDomain(NoticeEntity entity) {
    var key = Objects.requireNonNull(entity.getKey(), "key");
    return new Notice(Objects.requireNonNull(key.getExchangeId(), "exchangeId"),
      NoticeKind.valueOf(Objects.requireNonNull(key.getKind(), "kind")),
      NoticeOutcome.valueOf(Objects.requireNonNull(entity.getOutcome(), "outcome")), entity.getMessageId(),
      Objects.requireNonNull(entity.getRecordedAt(), "recordedAt"));
  }
}
