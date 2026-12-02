package com.cryptoswap.exchange.domain.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Reads the audit trail of operator actions (#3, story 74).
@Service
@RequiredArgsConstructor
public class OperatorActionQueryHandler {

  private final OperatorActionRepository actions;

  @Transactional(readOnly = true)
  public OperatorActionPage list(ListOperatorActionsQuery query) {
    return actions.find(query);
  }
}
