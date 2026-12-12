package com.cryptoswap.exchange.domain.operatoraction;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OperatorActionCommandHandler {

  private final OperatorActionRepository actions;
  private final Clock clock;

  @Transactional
  public void recordReturnRefused(UserDetails operator, OperatorActionSubject subject, String reason) {
    actions.save(OperatorAction.record(operator, OperatorActionType.RETURN_DESTINATION_REFUSED, subject, reason,
      clock));
  }
}
