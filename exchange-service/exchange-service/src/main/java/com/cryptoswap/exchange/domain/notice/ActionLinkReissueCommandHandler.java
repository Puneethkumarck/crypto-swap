package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActionLinkReissueCommandHandler {

  private final ActionLinkReissueRepository reissues;
  private final OperatorActionRepository actions;
  private final Clock clock;

  @Transactional
  public ActionLinkReissue order(UUID exchangeId, UUID publicId, ActionLinkOrder order, UserDetails operator) {
    var ordered = reissues.order(ActionLinkReissue.order(exchangeId, order, clock));
    actions.save(OperatorAction.record(operator, OperatorActionType.REISSUE_ACTION_LINK,
      new OperatorActionSubject(SubjectType.EXCHANGE, publicId.toString()), order.reason(), clock));
    log.info("Action link reissue ordered exchangeId={}", publicId);
    return ordered;
  }

  @Transactional
  public ActionLinkReissue settle(ActionLinkReissue reissue, EmailReceipt receipt) {
    return reissues.settle(reissue.settle(receipt, clock));
  }
}
