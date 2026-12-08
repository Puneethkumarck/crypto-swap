package com.cryptoswap.exchange.domain.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;

public interface OperatorActionRepository {

  OperatorAction save(OperatorAction action);

  boolean recordOnce(OperatorAction keyedAction);

  OperatorActionPage find(ListOperatorActionsQuery query);
}
