package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import com.cryptoswap.exchange.infrastructure.db.operatoraction.mapper.OperatorActionEntityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Locale;
import java.util.Objects;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class OperatorActionRepositoryAdapter implements OperatorActionRepository {

  private static final String KEY_CONSTRAINT = "uq_exchange_operator_action_key";

  private final OperatorActionJpaRepository actions;
  private final OperatorActionEntityMapper mapper;
  private final TransactionTemplate transactions;

  @Override
  public OperatorAction save(OperatorAction action) {
    return mapper.toDomain(actions.save(mapper.toEntity(action)));
  }

  @Override
  public boolean recordOnce(OperatorAction keyedAction) {
    var key = Objects.requireNonNull(keyedAction.idempotencyKey(), "idempotencyKey");
    try {
      transactions.executeWithoutResult(status -> actions.saveAndFlush(mapper.toEntity(keyedAction)));
      return true;
    } catch (DataIntegrityViolationException e) {
      if (!violatesKey(e)) {
        throw e;
      }
      var recorded = actions.findByActionAndSubjectTypeAndSubjectAndIdempotencyKey(keyedAction.action(),
        keyedAction.subject().type(), keyedAction.subject().reference(), key).orElseThrow(() -> e);
      if (!Objects.equals(recorded.getOperator(), keyedAction.operator().name())
        || !Objects.equals(recorded.getReason(), keyedAction.reason())) {
        throw IdempotencyException.operatorActionKeyReused(key);
      }
      log.info("Operator action already recorded for its key action={} subjectType={} subject={}",
        keyedAction.action(), keyedAction.subject().type(), keyedAction.subject().reference());
      return false;
    }
  }

  @Override
  public OperatorActionPage find(ListOperatorActionsQuery query) {
    var page = actions.findBySubjectTypeAndSubjectOrderByActedAtDescIdDesc(query.subject().type(),
      query.subject().reference(), PageRequest.of(query.page(), query.size()));
    return new OperatorActionPage(page.getContent().stream().map(mapper::toDomain).toList(), query.page(),
      query.size(), page.getTotalElements());
  }

  private static boolean violatesKey(DataIntegrityViolationException e) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(KEY_CONSTRAINT);
  }
}
