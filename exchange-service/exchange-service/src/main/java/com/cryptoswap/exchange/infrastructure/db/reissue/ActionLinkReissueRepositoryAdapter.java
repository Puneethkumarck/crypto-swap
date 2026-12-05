package com.cryptoswap.exchange.infrastructure.db.reissue;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.notice.ActionLinkReissueRepository;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.infrastructure.db.reissue.mapper.ActionLinkReissueEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// A reissue is inserted, never merged, so a second order with one key for one Exchange breaks the primary key and is
// answered as a concurrent change rather than written over the first (#43). Its outcome is written once: a second
// settle of the same row, by a retry that sent in parallel, writes nothing and reads the outcome on file.
@Component
@RequiredArgsConstructor
public class ActionLinkReissueRepositoryAdapter implements ActionLinkReissueRepository {

  // MySQL's error for a duplicate key.
  private static final int DUPLICATE_ENTRY = 1062;

  private final ActionLinkReissueJpaRepository reissues;
  private final ActionLinkReissueEntityMapper mapper;
  private final EntityManager entityManager;

  @Override
  @Transactional(readOnly = true)
  public Optional<ActionLinkReissue> find(UUID exchangeId, String idempotencyKey) {
    return reissues.findById(new ActionLinkReissueKey(exchangeId, idempotencyKey)).map(mapper::toDomain);
  }

  @Override
  @Transactional
  public ActionLinkReissue order(ActionLinkReissue reissue) {
    var entity = mapper.toEntity(reissue);
    try {
      entityManager.persist(entity);
      entityManager.flush();
    } catch (ConstraintViolationException e) {
      if (e.getErrorCode() == DUPLICATE_ENTRY) {
        throw ConcurrentChangeException.ofActionLinkReissue(reissue.idempotencyKey(), e);
      }
      throw e;
    }
    return mapper.toDomain(entity);
  }

  // Answers the reissue as it is on file afterwards. Throws IllegalStateException when it is not on file.
  @Override
  @Transactional
  public ActionLinkReissue settle(ActionLinkReissue reissue) {
    var key = new ActionLinkReissueKey(reissue.exchangeId(), reissue.idempotencyKey());
    reissues.settleOnce(key, Objects.requireNonNull(reissue.outcome(), "outcome"), reissue.messageId(),
      Objects.requireNonNull(reissue.settledAt(), "settledAt"));
    return reissues.findById(key).map(mapper::toDomain)
      .orElseThrow(() -> new IllegalStateException("No reissue %s".formatted(reissue.idempotencyKey())));
  }
}
