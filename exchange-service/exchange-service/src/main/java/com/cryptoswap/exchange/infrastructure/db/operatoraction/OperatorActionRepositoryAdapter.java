package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import com.cryptoswap.exchange.infrastructure.db.operatoraction.mapper.OperatorActionEntityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OperatorActionRepositoryAdapter implements OperatorActionRepository {

  private final OperatorActionJpaRepository actions;
  private final OperatorActionEntityMapper mapper;

  @Override
  public OperatorAction save(OperatorAction action) {
    try {
      return mapper.toDomain(actions.saveAndFlush(mapper.toEntity(action)));
    } catch (DataIntegrityViolationException e) {
      var key = action.idempotencyKey();
      if (key == null) {
        throw e;
      }
      var recorded = actions.findByActionAndSubjectTypeAndSubjectAndIdempotencyKey(action.action(),
        action.subject().type(), action.subject().reference(), key).orElseThrow(() -> e);
      log.info("Operator action already recorded for its key action={} subjectType={} subject={}", action.action(),
        action.subject().type(), action.subject().reference());
      return mapper.toDomain(recorded);
    }
  }

  @Override
  public OperatorActionPage find(ListOperatorActionsQuery query) {
    var page = actions.findBySubjectTypeAndSubjectOrderByActedAtDescIdDesc(query.subject().type(),
      query.subject().reference(), PageRequest.of(query.page(), query.size()));
    return new OperatorActionPage(page.getContent().stream().map(mapper::toDomain).toList(), query.page(),
      query.size(), page.getTotalElements());
  }
}
