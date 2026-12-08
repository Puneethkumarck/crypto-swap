package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentOrder;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class KycDocumentService {

  private final ExchangeRepository exchanges;
  private final ComplianceReviewRecorder complianceReviews;
  private final OperatorActionRepository actions;
  private final Clock clock;

  public KycDocumentLink link(UUID exchangeId, KycDocumentOrder order, UserDetails operator) {
    if (exchanges.findByPublicId(exchangeId).isEmpty()) {
      throw ExchangeNotFoundException.of(exchangeId);
    }
    var link = complianceReviews.linkKycDocument(exchangeId, order.idempotencyKey(), order.documentReference(),
      operator);
    var recorded = actions.recordOnce(OperatorAction.keyed(operator, OperatorActionType.LINK_KYC_DOCUMENT,
      new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), order.reason(), order.idempotencyKey(),
      clock));
    log.info("KYC document linked exchangeId={} actionRecorded={}", exchangeId, recorded);
    return link;
  }
}
