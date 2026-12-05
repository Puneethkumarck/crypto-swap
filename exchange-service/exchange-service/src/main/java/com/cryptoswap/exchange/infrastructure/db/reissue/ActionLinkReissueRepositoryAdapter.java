package com.cryptoswap.exchange.infrastructure.db.reissue;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.notice.ActionLinkReissueRepository;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// A reissue is inserted, never merged, so a second order with one key for one Exchange breaks the primary key and is
// answered as a concurrent change rather than written over the first (#43). Its outcome is written once, onto the row
// on file.
@Component
@RequiredArgsConstructor
public class ActionLinkReissueRepositoryAdapter implements ActionLinkReissueRepository {

  // MySQL's error for a duplicate key.
  private static final int DUPLICATE_ENTRY = 1062;

  private final ActionLinkReissueJpaRepository reissues;
  private final EntityManager entityManager;

  @Override
  @Transactional(readOnly = true)
  public Optional<ActionLinkReissue> find(UUID exchangeId, String idempotencyKey) {
    return reissues.findById(new ActionLinkReissueKey(exchangeId, idempotencyKey))
      .map(ActionLinkReissueRepositoryAdapter::toDomain);
  }

  @Override
  @Transactional
  public ActionLinkReissue order(ActionLinkReissue reissue) {
    var entity = new ActionLinkReissueEntity();
    entity.setKey(new ActionLinkReissueKey(reissue.exchangeId(), reissue.idempotencyKey()));
    entity.setEmail(reissue.email());
    entity.setReason(reissue.reason());
    entity.setRequestedAt(reissue.requestedAt());
    try {
      entityManager.persist(entity);
      entityManager.flush();
    } catch (ConstraintViolationException e) {
      if (e.getErrorCode() == DUPLICATE_ENTRY) {
        throw ConcurrentChangeException.ofActionLinkReissue(reissue.idempotencyKey(), e);
      }
      throw e;
    }
    return toDomain(entity);
  }

  // Throws IllegalStateException when the reissue is not on file.
  @Override
  @Transactional
  public ActionLinkReissue settle(ActionLinkReissue reissue) {
    var entity = reissues.findById(new ActionLinkReissueKey(reissue.exchangeId(), reissue.idempotencyKey()))
      .orElseThrow(() -> new IllegalStateException("No reissue %s".formatted(reissue.idempotencyKey())));
    entity.setOutcome(Objects.requireNonNull(reissue.outcome(), "outcome").name());
    entity.setMessageId(reissue.messageId());
    entity.setSettledAt(reissue.settledAt());
    return toDomain(entity);
  }

  private static ActionLinkReissue toDomain(ActionLinkReissueEntity entity) {
    var key = Objects.requireNonNull(entity.getKey(), "key");
    var outcome = entity.getOutcome();
    return new ActionLinkReissue(Objects.requireNonNull(key.getExchangeId(), "exchangeId"),
      Objects.requireNonNull(key.getIdempotencyKey(), "idempotencyKey"),
      Objects.requireNonNull(entity.getEmail(), "email"), Objects.requireNonNull(entity.getReason(), "reason"),
      Objects.requireNonNull(entity.getRequestedAt(), "requestedAt"),
      outcome == null ? null : NoticeOutcome.valueOf(outcome), entity.getMessageId(), entity.getSettledAt());
  }
}
