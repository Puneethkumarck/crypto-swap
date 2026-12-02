package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import com.cryptoswap.exchange.infrastructure.db.operatoraction.mapper.OperatorActionEntityMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OperatorActionRepositoryAdapter implements OperatorActionRepository {

  private final OperatorActionJpaRepository actions;
  private final OperatorActionEntityMapper mapper;

  @Override
  public OperatorAction save(OperatorAction action) {
    return mapper.toDomain(actions.save(mapper.toEntity(action)));
  }

  @Override
  public OperatorActionPage find(ListOperatorActionsQuery query) {
    var page = actions.findBySubjectTypeAndSubjectOrderByActedAtDescIdDesc(query.subject().type(),
      query.subject().reference(), PageRequest.of(query.page(), query.size()));
    return new OperatorActionPage(page.getContent().stream().map(mapper::toDomain).toList(), query.page(),
      query.size(), page.getTotalElements());
  }
}
